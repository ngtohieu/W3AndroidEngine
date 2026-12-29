package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.TreeMap;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.IntIntMap;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.trigger.RemovableTriggerEvent;
import com.etheller.interpreter.ast.scope.trigger.Trigger;
import com.etheller.interpreter.ast.scope.variableevent.CLimitOp;
import com.etheller.interpreter.ast.util.GoneFromGame;
import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedDefault;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedTransient;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimThreadGuard;
import com.etheller.warsmash.parsers.jass.triggers.UnitGroup;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.item.CAbilityCastOnEvent;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.creeps.CCreepCastAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.orc.blademaster.CBuffWhirlWindCaster;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.PrimaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.SequenceUtils;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffTimedLife;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.timer.AltitudeAdjustmentTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.buff.ABTargetingBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUnitData;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedComponent;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitStateListener.CUnitStateNotifier;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.GenericSingleIconActiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.channel.ChannelAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.tinker.CAbilityEngineeringUpgrade;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityDisableType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.GetAbilityByRawcodeVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.autocast.AutocastType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.autocast.CAutocastAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityCargoHold;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CLevelingAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.harvest.CAbilityHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilityNeutralBuilding;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.listeners.CUnitAbilityEffectReactionListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityGoldMinable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityOverlayedMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.queue.CAbilityReviveHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.CAbilityType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.ABBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.buff.ABGenericAuraBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.buff.ABGenericTimedBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.buff.ABTimedTransformationBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.timer.DelayInstantTransformationTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.timer.EndFormTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.BehaviorAbilityVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorAttackMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorBoardTransport;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorFollow;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorHoldPosition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.build.AbstractCBehaviorBuild;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.jass.CBehaviorJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorPatrol;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorStop;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.harvest.CBehaviorReturnResources;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAreaTargetVisibility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CRegenType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackDamageTakenListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackDamageTakenModificationListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackEvasionListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackFinalDamageTakenModificationListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackPostDamageListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackPreDamageListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackPreDamageListenerPriority;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitDeathReplacementEffect;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitDeathReplacementEffectPriority;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitDefaultAccuracyCheckListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitDefaultLifestealListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitDefaultThornsListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.replacement.CUnitAttackModifier;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.replacement.CUnitAttackSettings;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CAttackProjectile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CProjectile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.listeners.CUnitAbilityProjReactionListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.listeners.CUnitAttackProjReactionListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorCategory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderNoTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetPoint;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CPlayerFogOfWar;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CUnitAttackVisionFogModifier;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.region.CRegion;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.region.CRegionManager;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.region.CRegionTriggerEnter;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.state.CUnitState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.upgrade.CUpgradeEffect;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.upgrade.CUpgradeEffectAttackSpeed;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponent;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CUnitAppliedUpgrade;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CUnitBehaviorChangeListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CUnitTypeJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingFx;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuffType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuffs;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.IgnoringAbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.CommandStringErrorKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.ResourceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitAcquisition.AutocastTargetFinderEnum;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitAcquisition.AutoAttackTargetFinderEnum;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitOrders.UseAbilityOnTargetByIdVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitPlacement.RegionCheckerImpl;

public class CUnit extends CWidget implements GoneFromGame {
	static final int CHEESY_UNIQUE_NUMBER = 1337;
	// The original game's free cell search for a unit covers 63 x 63 cells, 31 rings round the point.
	static final int UNIT_PLACE_SEARCH_CELLS = 63 * 63;

	private static final float MIN_CAST_REACH = 15.68f;

	private static final StateModBuff pauseBuff = new StateModBuff(StateModBuffType.PAUSED, 1);

	War3ID typeId;
	float facing; // degrees
	float handicap = 1f;
	/** Vertex color {r, g, b, a} the game gave the unit (abilities, scripts), or null for its type's tint. */
	private float[] vertexColor;
	/** The red, green and blue a script gave the unit, or null; a change of type keeps them. */
	private float[] scriptColor;
	// What spells lay on the color, apart from the one the game or a script gives, so that neither loses the other.
	private float[] spellAlphas;
	private boolean etherealTint;
	private float[] shownVertexColor;
	private Float scalingOverride;
	/** Null while no script has given the unit such a value. */
	private CUnitTypeOverrides typeOverrides;
	private Float animationWalkSpeedOverride;
	private Float animationRunSpeedOverride;
	/** Animation speed and blend time a script gave the unit, or null while it has given none; never read by the game. */
	private Float scriptTimeScale;
	private Float scriptBlendTime;
	/**
	 * The animation properties scripts added (true) or took off (false), in the order of the calls, or null while there
	 * are none; a call with the text of an earlier one takes its place, at the end. Never read by the game.
	 */
	private Map<String, Boolean> scriptAnimationProperties;
	/** Team color a script gave the unit with SetUnitColor, or -1 while it shows its owner's color. */
	@SavedDefault("-1")
	private int teamColorOverride = -1;
	/** The game step a spell last gave the unit to another player, -1 for never; read by interfaces only. */
	@SavedTransient
	private transient int spellOwnerChangeStep = -1;
	private float finalSpeed;


	CUnitDefaultThornsListener flatThornsListener = null;
	CUnitDefaultThornsListener percentThornsListener = null;
	CUnitDefaultLifestealListener lifestealListener = null;

	final List<StateModBuff> stateModBuffs = new ArrayList<>();
	@SavedComponent
	final NonStackingStatBuffs nonStackingStatBuffs = new NonStackingStatBuffs();
	@SavedComponent
	final CUnitDeathState death = new CUnitDeathState();
	@SavedComponent
	final CUnitAggroState aggro = new CUnitAggroState();
	@SavedComponent
	final CUnitProductionState production = new CUnitProductionState();
	@SavedComponent
	final CUnitVisibilityState visibility = new CUnitVisibilityState();
	@SavedComponent
	final CUnitAcquisitionState acquisition = new CUnitAcquisitionState();
	@SavedComponent
	final CUnitOrderState orders = new CUnitOrderState();
	@SavedComponent
	final CUnitRescueState rescue = new CUnitRescueState();
	@SavedComponent
	final CUnitStatsState stats = new CUnitStatsState();
	@SavedComponent
	final CUnitDefenseState defenseState = new CUnitDefenseState();
	@SavedComponent
	final CUnitIllusionState illusionState = new CUnitIllusionState();
	@SavedComponent
	final CUnitMovementState movement = new CUnitMovementState();
	@SavedComponent
	final CUnitInvulnerabilityState invulnerability = new CUnitInvulnerabilityState();
	@SavedComponent
	final CUnitPlacementState placement = new CUnitPlacementState();
	@SavedComponent
	final CUnitBlockedState blocked = new CUnitBlockedState();
	@SavedComponent
	final CUnitFoodState food = new CUnitFoodState();
	@SavedComponent
	final CUnitAutoState auto = new CUnitAutoState();
	final Map<String, List<NonStackingFx>> nonStackingFx = new HashMap<>();
	final Map<String, List<CBuff>> nonStackingDisplayBuffs = new HashMap<>();


	private int cooldownEndTime = 0;
	private int lastWalkTick = Integer.MIN_VALUE / 2;
	/** How far the last walking step took the unit, and the step it belongs to. */
	private float lastStepX;
	private float lastStepY;
	private int lastStepTick = Integer.MIN_VALUE / 2;
	int playerIndex;
	int fakePlayerIndex;

	final List<CAbility> abilities = new ArrayList<>();
	private final List<CAbility> disabledAbilities = new ArrayList<>();
	/** The target art of the passive item abilities the unit has (a worn weapon or shield); null while it has none. */
	private Map<CAbility, SimulationRenderComponent> itemAbilityArt;
	final Set<CUnitAppliedUpgrade> appliedUpgrades = new LinkedHashSet<>();
	final List<Trigger> onTickTriggers = new ArrayList<>();

	CUnitType unitType;
	/** Which unit made before the game started this is, counting from 0. */
	private int startCreationIndex;
	/** The index of the last unit of this unit's type made before the game started; null for a unit made later. */
	private int[] startTypeLastIndex;


	final EnumSet<CUnitClassification> classifications = EnumSet.noneOf(CUnitClassification.class);
	final EnumSet<CTargetType> targetedAs = EnumSet.noneOf(CTargetType.class);

	/** The last enumeration that met the unit; see CWorldCollision. */
	@SavedTransient
	transient long enumStamp;

	@SavedTransient
	transient CUnitAnimationListener unitAnimationListener;

	// if you use triggers for this then the transient tag here becomes really
	// questionable -- it already was -- but I meant for those to inform us
	// which fields shouldn't be persisted if we do game state save later
	transient CUnitStateNotifier stateNotifier = new CUnitStateNotifier();
	transient List<StateListenerUpdate> stateListenersUpdates = new ArrayList<>();
	float acquisitionRange;
	transient CAutocastAbility autocastAbility = null;
	EnumSet<CTargetType> priorityAttackTargets = null;

	transient CBehaviorMove moveBehavior;
	transient CBehaviorAttack attackBehavior;
	private transient CBehaviorAttackMove attackMoveBehavior;
	private transient CBehaviorFollow followBehavior;
	transient CBehaviorPatrol patrolBehavior;
	transient CBehaviorStop stopBehavior;
	transient CBehaviorHoldPosition holdPositionBehavior;
	private transient CBehaviorBoardTransport boardTransportBehavior;
	boolean structure;
	boolean uprooted;
	boolean hidden = false;
	private boolean leftOutOfUnitCount;
	/** Never counted in its player's techtree, so neither its death nor a new owner takes it off there. */
	boolean leftOutOfTechtree;
	private transient CUnit loadedIn;
	boolean removedFromGame;
	/** Between RemoveUnit and the end of the step that carries it out; the unit is in the lists but out of every search. */
	private boolean removalPending;
	boolean paused = false;
	// A Channel that disables the other abilities also ignores a stop (measured on 1.29: it answers true, nothing ends).
	boolean channelOrdersLocked = false;
	private static final String PERCENT_DEFENSE_KEY = "percentDefense";
	private static final War3ID INVULNERABLE_ABILITY_ID = War3ID.fromString("Avul");
	/** A worker inside a gold mine or the Orc building it builds. */
	public static final StateModBuff INSIDE_INVULNERABLE = new StateModBuff(StateModBuffType.INVULNERABLE, 1);
	/** A unit raised by Animate Dead, for its whole life. */
	public static final StateModBuff ANIMATED_INVULNERABLE = new StateModBuff(StateModBuffType.INVULNERABLE, 1);
	private boolean magicImmune = false;
	private boolean alarmIgnored = false;
	/** The movement type number a script set, or null while the unit goes by its type's. */
	private Integer scriptMovementType = null;
	private MovementType scriptMovementOverride = null;
	private boolean limitedMagicImmune = false;
	/** The order a structure reads as its current one while the events of that order run; 0 outside them. */
	private int eventOrderId;
	/** The rally order of a unit just trained, while the events of the end of its training run; null outside them. */
	@SavedTransient
	private transient COrder unseenRallyOrder;
	/** The order the unit was on when its last spell began; its finish and end events still see it. */
	private int castOrderId;
	// Measured on 1.29: a Channel ability that answers to "channel" by script reports that id as its order. The alias
	// of the order the unit is on is state (it shapes what the order events and GetUnitCurrentOrder say after a load);
	// the pending one only lives inside one order native and is empty between steps.
	private int orderAliasFrom;
	private int orderAliasTo;
	@SavedTransient
	private int pendingOrderAliasFrom;
	@SavedTransient
	private int pendingOrderAliasTo;
	private final boolean selectable = false;
	static final Rectangle callForHelpRect = new Rectangle();
	static final float CREEP_ALERT_RADIUS = 800f;
	static final float GUARD_LOST_STOP = 48f;
	static final float GUARD_GIVE_UP_EXTRA_SECONDS = 1.5f;
	static final int GUARD_RETURN_NONE = 0;
	static final int GUARD_RETURN_LOST = 1;
	static final int GUARD_RETURN_GIVE_UP = 2;
	public static final War3ID CREEP_SLEEP = War3ID.fromString("Asla");
	/** Measured on 1.29: a unit left with less life than this is dead, and shows and keeps none. */
	public static final float LIFE_UNDER_WHICH_DEAD = 0.405f;
	CAbility finishedSpell;
	static final float SLEEP_AFTER_WAKE_SECONDS = 2.0f;
	private Boolean canSleepOverride;
	private String nameOverride;
	// The skin a script gave the unit (BlzSetUnitSkin); null is the unit's own type.
	private War3ID scriptSkinId;
	private int scriptPauseCount;
	private boolean scriptPaused;
	private boolean heroGlowAllowed = true;
	private boolean teamGlowShown = true;
	static final float DEFAULT_RESCUE_RANGE = 414.5f;
	static final int RESCUE_REPEAT_TICKS = CTimer.wholeSteps(1);
	private COrder scriptAnimationOrder = null;
	private int powerWorkers;


	private int triggerEditorCustomValue;

	List<CUnitAttack> unitSpecificAttacks;
	private List<CUnitAttack> unitSpecificCurrentAttacks;
	private boolean disableAttacks;
	final CUnitAttackVisionFogModifier attackFogMod;

	private final Map<CUnitAttackPreDamageListenerPriority, List<CUnitAttackPreDamageListener>> preDamageListeners = new HashMap<>();
	private final List<CUnitAttackPostDamageListener> postDamageListeners = new ArrayList<>();
	final List<CUnitAttackDamageTakenModificationListener> damageTakenModificationListeners = new ArrayList<>();
	final List<CUnitAttackFinalDamageTakenModificationListener> finalDamageTakenModificationListeners = new ArrayList<>();
	final List<CUnitAttackDamageTakenListener> damageTakenListeners = new ArrayList<>();
	/** Null for a unit that never had one. */
	List<CUnitBonusSource> bonusSources;
	/** Null for a unit without one. */
	private List<CAbilityCastOnEvent> eventCasts;
	private float healingReceivedFactor = 1f;
	private final List<Float> healingReceivedFactors = new ArrayList<>();
	final Map<CUnitDeathReplacementEffectPriority, List<CUnitDeathReplacementEffect>> deathReplacementEffects = new HashMap<>();
	final List<CUnitAttackEvasionListener> evasionListeners = new ArrayList<>();
	final List<CUnitAttackProjReactionListener> attackProjReactionListeners = new ArrayList<>();
	final List<CUnitAbilityProjReactionListener> abilityProjReactionListeners = new ArrayList<>();
	final List<CUnitAbilityEffectReactionListener> abilityEffectReactionListeners = new ArrayList<>();
	final List<CUnitAttackModifier> attackModifiers = new ArrayList<>();

	private final List<CUnitBehaviorChangeListener> behaviorChangeListeners = new ArrayList<>();

	transient Set<CRegion> containingRegions = new LinkedHashSet<>();
	transient Set<CRegion> priorContainingRegions = new LinkedHashSet<>();
	transient boolean regionEventsDeferred;
	transient boolean regionEventsLate;
	transient boolean regionEventsSnapshot;
	transient float deadScriptLife = Float.NaN;
	transient int deadScriptLifeTurnTick;
	transient List<PendingRegionEvent> pendingRegionEvents;

	private final IntIntMap rawcodeToCooldownExpireTime = new IntIntMap(4);
	private final IntIntMap rawcodeToCooldownStartTime = new IntIntMap(4);
	private final List<CAbilityCooldown> ownCooldowns = new ArrayList<>(0);
	/** The ability of a power up while it acts, within the moment it is taken. */
	private transient CAbility powerUpAbility;
	private CAbility spellEffectAbility;

	private CTimer fadeTimer;
	int fadeHoldGeneration = -1;
	/** Runs while the unit is in a timed form whose buff was taken away. */
	EndFormTimer formEndTimer;
	/** The form the unit is changing back from; it has no buff or time of its own any more. Never started. */
	private EndFormTimer formChangingBack;
	/** Puts the unit back in its own form at the end of the change back. */
	private DelayInstantTransformationTimer formWayBackTimer;

	private boolean usesAltMinimapIcon;

	private int creationOrder;
	/** The unit's place in the table of units (CUnitSlots). */
	private int slot;

	boolean unenumerable = false;



	private List<String> uniqueFlags = null;

	public CUnit(final int handleId, final int playerIndex, final float x, final float y, final float life,
			final War3ID typeId, final float facing, final float mana, final int maximumLife, final float lifeRegen,
			final int maximumMana, final float speed, final float maxSpeed, final float minSpeed, final CUnitType unitType) {
		super(handleId, x, y, life);
		this.playerIndex = playerIndex;
		this.fakePlayerIndex = playerIndex;
		this.typeId = typeId;
		this.facing = facing;
		this.stats.drawnFacing = this.facing;
		this.stats.drawnFacingTick = Integer.MIN_VALUE;
		this.stats.mana = mana;
		this.stats.baseMaximumLife = maximumLife;
		this.stats.maximumLife = maximumLife;
		this.stats.lifeRegen = lifeRegen;
		this.stats.manaRegen = unitType.getManaRegen();
		this.stats.baseMaximumMana = maximumMana;
		this.stats.maximumMana = maximumMana;
		this.stats.maxSpeed = maxSpeed;
		this.stats.minSpeed = minSpeed;
		this.stats.baseSpeed = speed;
		this.placement.flyHeight = unitType.getStartFlyHeight();
		this.placement.turnRate = unitType.getTurnRate();
		this.placement.propWindow = unitType.getPropWindow();
		this.unitType = unitType;
		setDefenseType(unitType.getDefenseType());
		this.classifications.addAll(unitType.getClassifications());
		this.targetedAs.addAll(unitType.getTargetedAs());
		this.acquisitionRange = unitType.getDefaultAcquisitionRange();
		this.structure = unitType.isBuilding();
		this.stopBehavior = new CBehaviorStop(this);
		this.orders.defaultBehavior = this.stopBehavior;
		this.death.raisable = unitType.isRaise();
		this.death.decays = unitType.isDecay();
		initializeListenerLists();
		addPreDamageListener(CUnitAttackPreDamageListenerPriority.ACCURACY, new CUnitDefaultAccuracyCheckListener());
		this.attackFogMod = new CUnitAttackVisionFogModifier(this, playerIndex);
		CUnitStats.computeAllDerivedFields(this);
	}

	/** A unit that is gone from the game, for an id that stays taken; see {@link GoneUnit}. */
	static CUnit gone(final int handleId, final int playerIndex, final War3ID typeId, final CUnitType unitType) {
		final CUnit unit = new CUnit(handleId, playerIndex, 0, 0, 0, typeId, 0, 0, 0, 0, 0, 0, 0, 0, unitType);
		unit.hidden = true;
		unit.removedFromGame = true;
		unit.unitAnimationListener = CUnitAnimationListener.NONE;
		unit.releaseHandle();
		unit.keepHandleId();
		return unit;
	}

	public void beginBehavior(final CSimulation game, final CBehavior behavior) {
		CUnitOrders.beginBehavior(this, game, behavior);
	}

	public void beginBehavior(final CSimulation game, final CBehavior behavior, boolean interrupted) {
		CUnitOrders.beginBehavior(this, game, behavior, interrupted);
	}

	public CBehavior finishMoveBehavior(final CSimulation game, final CBehavior behavior) {
		fireBehaviorChangeEvent(game, behavior, false);

		return behavior.update(game);
	}

	public void fireBehaviorChangeEvent(final CSimulation game, final CBehavior behavior, final boolean ongoing) {
		if (this.behaviorChangeListeners.isEmpty()) {
			return;
		}
		final CListenerWalk walk = game.getListenerWalk();
		final int first = walk.start(this.behaviorChangeListeners);
		try {
			for (int i = first, end = walk.end(); i < end; i++) {
				walk.<CUnitBehaviorChangeListener>get(i).onChange(game, this, this.orders.currentBehavior, behavior,
						ongoing);
			}
		}
		finally {
			walk.finish(first);
		}
	}

	/** Whether the unit is in a fight it took up by itself (acquired a target, answered a call for help), not one it was ordered into. */
	public boolean isFightingByItself() {
		return this.aggro.postFight || this.aggro.guardEngaged;
	}

	/** Whether the unit fights now, or walks to a target, that it chose by itself; also on the way of an attack-move. */
	public boolean isInFightOfItsOwn() {
		return CUnitAggro.isInFightOfItsOwn(this);
	}

	/** Notes for a unit that a spell keeps from attacking by itself whether it was cast in such a fight. */
	public void setCastInOwnFight(final boolean castInOwnFight) {
		this.aggro.castInOwnFight = castInOwnFight;
	}

	/** Whether the unit takes targets it was not ordered to attack; Wind Walk and Invisibility keep it from that. */
	public boolean isAttackingByItself() {
		return this.auto.autoAttack;
	}

	/** Ends such a fight without the walk back to the unit's post. */
	public void endFightWithoutReturn() {
		CUnitAggro.endFightWithoutReturn(this);
	}

	/**
	 * Measured on 1.29: after an instant spell ended the order the unit was on (Berserk, Divine Shield, Defend) the unit
	 * does not look for something to attack by itself until it is given an order again.
	 */
	public void stopLookingForTargets() {
		this.acquisition.nextIdleAcquireScanTick = Integer.MAX_VALUE;
	}

	/** Ends the behavior if a stun has interrupted it; without the stun it has ended already. */
	public void endIfInterrupted(final CSimulation game, final CBehavior behavior) {
		if ((this.orders.interruptedBehavior == behavior) && CUnitOrders.dropInterruptedOrder(this, game)) {
			this.stateNotifier.ordersChanged();
		}
	}

	public void endCurrentOrder(final CSimulation game) {
		CUnitOrders.endCurrentOrder(this, game);
	}

	public void performDefaultBehavior(final CSimulation game) {
		beginBehavior(game, this.orders.defaultBehavior, true);
	}

	public void regeneratePathingInstance(final CSimulation game, final ArgbImage buildingPathingPixelMap) {
		CUnitPlacement.regeneratePathingInstance(this, game, buildingPathingPixelMap);
	}

	public float getLifeRegenBonus() {
		return this.stats.lifeRegenBonus;
	}

	public void setLifeRegenStrengthBonus(final float lifeRegenStrengthBonus) {
		this.stats.lifeRegenStrengthBonus = lifeRegenStrengthBonus;
		computeDerivedFields(NonStackingStatBuffType.HPGEN);
	}

	/** Starts the time a form lasts without its buff. */
	public void setFormEndTimer(final CSimulation game, final EndFormTimer timer) {
		if (this.formEndTimer != null) {
			this.formEndTimer.kill(game);
		}
		this.formEndTimer = timer;
		timer.start(game);
	}

	public void clearFormEndTimer(final EndFormTimer timer) {
		if (this.formEndTimer == timer) {
			this.formEndTimer = null;
		}
	}

	/** The unit has left the form of the ability already, or takes it anew. */
	public void dropFormEndTimer(final CSimulation game, final AbilityBuilderAbility form) {
		if ((this.formEndTimer != null) && this.formEndTimer.isFormOf(form)) {
			this.formEndTimer.kill(game);
			this.formEndTimer = null;
		}
		if ((this.formChangingBack != null) && this.formChangingBack.isFormOf(form)) {
			this.formChangingBack = null;
			if (this.formWayBackTimer != null) {
				this.formWayBackTimer.kill(game);
				this.formWayBackTimer = null;
			}
		}
	}

	public EndFormTimer getFormChangingBack() {
		return this.formChangingBack;
	}

	/** The form the unit has without a buff, or is changing back from; null if there is none. */
	public ABTimedTransformationBuff getFormWithoutBuff() {
		final EndFormTimer form = this.formEndTimer != null ? this.formEndTimer : this.formChangingBack;
		return form == null ? null : form.getForm();
	}

	/** The change back takes a while, in which the unit is still in the form. */
	public void setFormChangingBack(final EndFormTimer form) {
		this.formChangingBack = form;
		this.formWayBackTimer = null;
	}

	/** Starts the way back of the form the unit is changing back from. */
	public void startFormWayBack(final CSimulation game, final DelayInstantTransformationTimer timer) {
		this.formWayBackTimer = timer;
		timer.start(game);
	}

	public void clearFormWayBack(final DelayInstantTransformationTimer timer) {
		if (this.formWayBackTimer == timer) {
			this.formWayBackTimer = null;
		}
	}

	/**
	 * A dying unit ends the form it has without a buff, or is changing back from, as it does one with its buff; only a hero
	 * that of an ability without a button.
	 */
	void endFormsWithoutBuffOnDeath(final CSimulation game) {
		final EndFormTimer changingBack = this.formChangingBack;
		if ((changingBack != null) && (isHero() || (changingBack.getForm() != null))) {
			this.formChangingBack = null;
			changingBack.endForm(game);
		}
		final EndFormTimer timer = this.formEndTimer;
		if ((timer != null) && (isHero() || (timer.getForm() != null))) {
			this.formEndTimer = null;
			timer.kill(game);
			timer.endForm(game);
		}
	}

	public void setFadeTimer(final CTimer whichTimer) {
		this.fadeTimer = whichTimer;
		this.fadeHoldGeneration = -1;
	}

	public CTimer getFadeTimer() {
		return this.fadeTimer;
	}

	public byte getInvisLevels() {
		return this.visibility.invisLevels;
	}

	public void addNonStackingStatBuff(final CSimulation game, final NonStackingStatBuff buff) {
		this.nonStackingStatBuffs.add(buff);
		if (buff.getBuffType().isHeroStat()) {
			computeDerivedHeroFields(game, buff.getBuffType());
		} else {
			computeDerivedFields(buff.getBuffType());
		}
	}

	public void removeNonStackingStatBuff(final CSimulation game, final NonStackingStatBuff buff) {
		this.nonStackingStatBuffs.remove(buff, getTypeId());
		if (buff.getBuffType().isHeroStat()) {
			computeDerivedHeroFields(game, buff.getBuffType());
		} else {
			computeDerivedFields(buff.getBuffType());
		}
	}

	/** Removes the buff, or one like it: what gave it may be made anew when a saved game is loaded. */
	public void removeNonStackingStatBuffOrAlike(final CSimulation game, final NonStackingStatBuff buff) {
		removeNonStackingStatBuff(game, this.nonStackingStatBuffs.heldLike(buff));
	}

	/**
	 * For a loaded game: older versions gave the attack speed of an upgrade under a random key, beside which the bonus
	 * of the next level would count too.
	 */
	void renewUpgradeAttackSpeed(final CSimulation game) {
		if (!this.nonStackingStatBuffs.dropRandomKeys(NonStackingStatBuffType.ATKSPD)) {
			return;
		}
		for (final CUnitAppliedUpgrade applied : this.appliedUpgrades) {
			for (final CUpgradeEffect effect : applied.getType().getUpgradeEffects()) {
				if (effect instanceof CUpgradeEffectAttackSpeed) {
					effect.apply(game, this, applied.getLevel());
				}
			}
		}
		computeDerivedFields(NonStackingStatBuffType.ATKSPD);
	}

	public void addStateModBuff(final StateModBuff listener) {
		if (!this.stateModBuffs.contains(listener)) {
			this.stateModBuffs.add(0, listener);
		}
	}

	public void removeStateModBuff(final StateModBuff listener) {
		this.stateModBuffs.remove(listener);
	}

	/** Removes the buff, or one like it: what gave it may be made anew when a saved game is loaded. */
	public void removeStateModBuffOrAlike(final StateModBuff listener) {
		if (this.stateModBuffs.remove(listener)) {
			return;
		}
		for (int i = 0; i < this.stateModBuffs.size(); i++) {
			final StateModBuff held = this.stateModBuffs.get(i);
			if ((held.getBuffType() == listener.getBuffType()) && (held.getValue() == listener.getValue())) {
				this.stateModBuffs.remove(i);
				return;
			}
		}
	}

	public void removeAllStateModBuffs(final StateModBuffType type) {
		for (int i = this.stateModBuffs.size() - 1; i >= 0; i--) {
			if (this.stateModBuffs.get(i).getBuffType() == type) {
				this.stateModBuffs.remove(i);
			}
		}
	}

	public void computeUnitState(final CSimulation game, final StateModBuffType type) {
		CUnitStats.computeUnitState(this, game, type);
	}

	public void computeDerivedFields(final NonStackingStatBuffType type) {
		CUnitStats.computeDerivedFields(this, type);
	}

	public void computeDerivedHeroFields(final CSimulation game, final NonStackingStatBuffType type) {
		CUnitStats.computeDerivedHeroFields(this, game, type);
	}

	public NonStackingFx addNonStackingFx(final CSimulation game, final String stackingKey, final War3ID id,
			final CEffectType target) {
		return CUnitStats.addNonStackingFx(this, game, stackingKey, id, target);
	}

	public void removeNonStackingFx(final CSimulation game, final NonStackingFx fx) {
		CUnitStats.removeNonStackingFx(this, game, fx);
	}

	public void addNonStackingDisplayBuff(final CSimulation game, final String stackingKey, final CBuff buff) {
		CUnitStats.addNonStackingDisplayBuff(this, game, stackingKey, buff);
	}

	public void removeNonStackingDisplayBuff(final CSimulation game, final String stackingKey, final CBuff buff) {
		CUnitStats.removeNonStackingDisplayBuff(this, game, stackingKey, buff);
	}

	/**
	 * Takes off a buff for a script. That of an aura goes with all it gives, from every carrier around, until they look
	 * for units again.
	 */
	public void removeByScript(final CSimulation game, final CBuff buff) {
		if (buff instanceof ABGenericAuraBuff) {
			CUnitStats.leaveAuras(this, game, (ABGenericAuraBuff) buff);
			if (!this.abilities.contains(buff)) {
				return;
			}
		}
		remove(game, buff);
	}

	private void initializeListenerLists() {
		for (final CUnitAttackPreDamageListenerPriority priority : CUnitAttackPreDamageListenerPriority.values()) {
			this.preDamageListeners.put(priority, new ArrayList<>());
		}
		for (final CUnitDeathReplacementEffectPriority priority : CUnitDeathReplacementEffectPriority.values()) {
			this.deathReplacementEffects.put(priority, new ArrayList<>());
		}
	}

	public void setManaRegenIntelligenceBonus(final float manaRegenIntelligenceBonus) {
		this.stats.manaRegenIntelligenceBonus = manaRegenIntelligenceBonus;
		computeDerivedFields(NonStackingStatBuffType.MPGEN);
	}

	public void setLifeRegenBonus(final float lifeRegenBonus) {
		this.stats.lifeRegenBonus = lifeRegenBonus;
		computeDerivedFields(NonStackingStatBuffType.HPGEN);
	}

	public void setManaRegenBonus(final float manaRegenBonus) {
		this.stats.manaRegenBonus = manaRegenBonus;
		computeDerivedFields(NonStackingStatBuffType.MPGEN);
	}

	public void setManaRegen(final float manaRegen) {
		this.stats.manaRegen = manaRegen;
		computeDerivedFields(NonStackingStatBuffType.MPGEN);
	}

	public float getManaRegenBonus() {
		return this.stats.manaRegenBonus;
	}

	public float getManaRegen() {
		return this.stats.manaRegen;
	}

	public void setAgilityDefensePermanentBonus(final float agilityDefensePermanentBonus) {
		this.defenseState.agilityDefensePermanentBonus = agilityDefensePermanentBonus;
		computeDerivedFields(NonStackingStatBuffType.DEF);
	}

	public void setAgilityDefenseTemporaryBonus(final float agilityDefenseTemporaryBonus) {
		this.defenseState.agilityDefenseTemporaryBonus = agilityDefenseTemporaryBonus;
		computeDerivedFields(NonStackingStatBuffType.DEF);
	}

	public void setAgilityMoveBonus(final float agilityMoveBonus) {
		this.defenseState.agilityMoveBonus = agilityMoveBonus;
		computeDerivedFields(NonStackingStatBuffType.MVSPD);
	}

	public void setPermanentDefenseBonus(final int permanentDefenseBonus) {
		this.defenseState.permanentDefenseBonus = permanentDefenseBonus;
		computeDerivedFields(NonStackingStatBuffType.DEF);
	}

	public int getPermanentDefenseBonus() {
		return this.defenseState.permanentDefenseBonus;
	}

	/** BlzSetUnitArmor: the base armor changes so the total is the given value; bonuses keep adding on top. */
	public void setTotalDefense(final float totalDefense) {
		this.defenseState.scriptDefenseBonus += totalDefense - this.defenseState.currentDefense;
		computeDerivedFields(NonStackingStatBuffType.DEF);
	}

	public void setTemporaryDefenseBonus(final float temporaryDefenseBonus) {
		this.defenseState.temporaryDefenseBonus = temporaryDefenseBonus;
		computeDerivedFields(NonStackingStatBuffType.DEF);
	}

	public float getTemporaryDefenseBonus() {
		return this.defenseState.temporaryDefenseBonus;
	}

	/** Adds to, or takes from, the part of the unit's own defense it has on top of it; these parts add up. */
	public void addPercentDefenseBonus(final CSimulation game, final float percent) {
		final List<NonStackingStatBuff> given = this.nonStackingStatBuffs.get(NonStackingStatBuffType.DEFPCT)
				.get(PERCENT_DEFENSE_KEY);
		float total = percent;
		if (given != null) {
			total += given.get(0).getValue();
			removeNonStackingStatBuff(game, given.get(0));
		}
		if (Math.abs(total) > 0.0001f) {
			addNonStackingStatBuff(game,
					new NonStackingStatBuff(NonStackingStatBuffType.DEFPCT, PERCENT_DEFENSE_KEY, total));
		}
	}

	public float getTotalTemporaryDefenseBonus() {
		return this.defenseState.totalTemporaryDefenseBonus;
	}

	public int getCurrentDefenseDisplay() {
		return this.defenseState.currentDefenseDisplay;
	}

	public void setUnitAnimationListener(final CUnitAnimationListener unitAnimationListener) {
		this.unitAnimationListener = unitAnimationListener;
		this.unitAnimationListener.playAnimation(true, PrimaryTag.STAND, SequenceUtils.EMPTY, 1.0f, true);
	}

	public CUnitAnimationListener getUnitAnimationListener() {
		return this.unitAnimationListener;
	}

	public void registerOnTickEvent(final Trigger trigger) {
		this.onTickTriggers.add(trigger);
		this.stateNotifier.abilitiesChanged();
	}

	public void unregisterOnTickEvent(final Trigger trigger) {
		this.onTickTriggers.remove(trigger);
		this.stateNotifier.abilitiesChanged();
	}

	@Override
	void dropEvents() {
		super.dropEvents();
		for (final Trigger trigger : this.onTickTriggers) {
			trigger.forgetEventsFrom(this);
		}
		this.onTickTriggers.clear();
	}

	/** A change of unit type adds the abilities the unit keeps once more, and their art goes on the new model. */
	void showItemAbilityArt(final CSimulation simulation, final CAbility ability) {
		if (!CItemAbilityArt.isShown(ability.getCode())) {
			return;
		}
		hideItemAbilityArt(ability);
		if (this.itemAbilityArt == null) {
			this.itemAbilityArt = new HashMap<>();
		}
		this.itemAbilityArt.put(ability,
				simulation.createPersistentSpellEffectOnUnit(this, ability.getAlias(), CEffectType.TARGET));
	}

	void hideItemAbilityArt(final CAbility ability) {
		final SimulationRenderComponent art = this.itemAbilityArt == null ? null : this.itemAbilityArt.remove(ability);
		if (art != null) {
			art.remove();
		}
	}

	public void add(final CSimulation simulation, final CAbility ability) {
		this.abilities.add(ability);
		ability.onAddDisabled(simulation, this);
		simulation.onAbilityAddedToUnit(this, ability);
		if (!ability.isRequirementsMet(simulation, this)) {
			ability.setDisabled(true, CAbilityDisableType.REQUIREMENTS);
		}
		if (simulation.getPlayer(this.playerIndex).isAbilityDisabled(ability.getAlias())) {
			ability.setDisabled(true, CAbilityDisableType.PLAYER);
		}
		if (ability.isDisabled()) {
			// A form its unit is made in may have switched it off already.
			if (!this.disabledAbilities.contains(ability)) {
				this.disabledAbilities.add(ability);
			}
		} else {
			ability.onAdd(simulation, this);
			startAutocastLooks(simulation, ability);
		}
		CAbilityEngineeringUpgrade.onAbilityAdded(simulation, this, ability);
		this.stateNotifier.abilitiesChanged();
	}

	public void add(final CSimulation simulation, final CBuff ability) {
		if (this.removedFromGame) {
			return;
		}
		if (((isDead() && this.death.takesNoBuffs) || this.removalPending)
				&& !(ability instanceof CBuffTimedLife) && !(ability instanceof ABTargetingBuff)) {
			// Nothing would take it off: it comes in the events of the unit's own death or removal, or right after them.
			ability.onUnitRemovedFromGame(simulation, this);
			return;
		}
		int index = this.abilities.indexOf(ability);
		if (index >= 0 && (ability instanceof ABGenericTimedBuff)) {
			final ABGenericTimedBuff present = (ABGenericTimedBuff) this.abilities.get(index);
			if (present.isReplacedBy((ABGenericTimedBuff) ability)) {
				remove(simulation, present);
				add(simulation, ability);
				return;
			}
			present.updateExpiration(simulation, this);
			if (present != ability) {
				// The new one only renewed it and is never removed itself.
				((ABGenericTimedBuff) ability).cleanUpUniqueValues();
			}
		} else {
			this.abilities.add(ability);
			simulation.onAbilityAddedToUnit(this, ability);
			ability.onAdd(simulation, this);
			this.stateNotifier.abilitiesChanged();
		}
	}

	/** Measured on 1.29: an autocast ability a unit gets looks for its first target at once. */
	private void startAutocastLooks(final CSimulation simulation, final CAbility ability) {
		if ((this.autocastAbility == null) && (ability instanceof CAutocastAbility)
				&& (((CAutocastAbility) ability).getAutocastType() != AutocastType.NONE)
				&& (((CAutocastAbility) ability).getAutocastType() != AutocastType.NOAUTOCASTBEHAVIOR)) {
			CUnitAcquisition.startAutocastLooks(this, simulation, (CAutocastAbility) ability);
		}
	}

	/** The autocast spell the unit was just given takes the place of the one that was on, and looks at once. */
	public void turnOnGivenAutocast(final CSimulation simulation, final CAutocastAbility ability) {
		if ((ability.getAutocastType() == AutocastType.NONE)
				|| (ability.getAutocastType() == AutocastType.NOAUTOCASTBEHAVIOR)) {
			return;
		}
		ability.setAutoCastOn(simulation, this, true, true);
		CUnitAcquisition.startAutocastLooks(this, simulation, ability);
	}

	/** Called by a behavior when an autocast begins, not when the unit sets out for its target. */
	public void onAutocastBegins(final CSimulation game, final CAbility ability) {
		CUnitAcquisition.onAutocastBegins(this, game, ability);
	}

	public void remove(final CSimulation simulation, final CAbility ability) {
		if (!this.abilities.contains(ability) && !this.disabledAbilities.contains(ability)) {
			// A script took the ability of an item away before the item was dropped.
			return;
		}
		if (ability.getItem() != null) {
			forgetOwnCooldown(ability);
		}
		// Measured (1.29): removing the ability of a spell that is channelling ends the cast like a stop.
		endChannelOf(simulation, ability);
		if ((ability instanceof ChannelAbility) && ((ChannelAbility) ability).getChannelSpell().isLockingOrders()) {
			// a channel that loses its ability ends, and the abilities it disabled are enabled again
			interruptChannel(simulation);
			releaseChannelOrdersLock(simulation);
		}
		if (this.disabledAbilities.contains(ability)) {
			this.abilities.remove(ability);
			this.disabledAbilities.remove(ability);
			simulation.onAbilityRemovedFromUnit(this, ability);
			ability.onRemoveDisabled(simulation, this);
			this.stateNotifier.abilitiesChanged();
		} else {
			this.abilities.remove(ability);
			simulation.onAbilityRemovedFromUnit(this, ability);
			ability.onRemove(simulation, this);
			ability.onRemoveDisabled(simulation, this);
			this.stateNotifier.abilitiesChanged();
		}
	}

	public void remove(final CSimulation simulation, final CBuff ability) {
		// By identity first: buffs compare equal across sources, and an equal one earlier in the list is not this one.
		boolean removed = false;
		for (int i = 0; i < this.abilities.size(); i++) {
			if (this.abilities.get(i) == ability) {
				this.abilities.remove(i);
				removed = true;
				break;
			}
		}
		if (!removed && !this.abilities.remove(ability)) {
			// It never took hold (of a unit that is being removed) or is gone already, so there is nothing of it to end.
			return;
		}
		simulation.onAbilityRemovedFromUnit(this, ability);
		if (forgetDisabledBuff(ability)) {
			ability.onRemoveDisabled(simulation, this);
		}
		else {
			ability.onRemove(simulation, this);
		}
		this.stateNotifier.abilitiesChanged();
	}

	/** Whether the buff was switched off, so that its effect has ended before; by identity, as above. */
	private boolean forgetDisabledBuff(final CBuff buff) {
		for (int i = 0; i < this.disabledAbilities.size(); i++) {
			if (this.disabledAbilities.get(i) == buff) {
				this.disabledAbilities.remove(i);
				return true;
			}
		}
		return false;
	}

	/** Another object of the same handle stands in for an ability the unit has, in its place. */
	void replaceAbility(final CSimulation simulation, final CAbility replaced, final CAbility replacement) {
		this.abilities.set(this.abilities.indexOf(replaced), replacement);
		final CAbilityInventory inventory = getInventoryData();
		if (inventory != null) {
			inventory.replaceItemAbility(replaced, replacement);
		}
		if ((this.itemAbilityArt != null) && this.itemAbilityArt.containsKey(replaced)) {
			this.itemAbilityArt.put(replacement, this.itemAbilityArt.remove(replaced));
		}
		if (!Collections.replaceAll(this.disabledAbilities, replaced, replacement)) {
			replacement.onAdd(simulation, this);
		}
	}

	/** Leaves the unit an ability at its level, but without effect and without its orders for good. */
	void switchOff(final CSimulation simulation, final CAbility ability) {
		ability.switchOff();
		if (!this.disabledAbilities.contains(ability)) {
			this.disabledAbilities.add(ability);
			ability.onRemove(simulation, this);
		}
		this.stateNotifier.abilitiesChanged();
	}

	/** Whether the effect of the ability on the unit has been ended while the unit keeps the ability. */
	public boolean isSwitchedOff(final CAbility ability) {
		return this.disabledAbilities.contains(ability);
	}

	/** For an ability that leaves the unit; whether it was switched off, so that its effect has ended before. */
	boolean forgetDisabledAbility(final CAbility ability) {
		return this.disabledAbilities.remove(ability);
	}

	public void checkDisabledAbilities(final CSimulation simulation, final boolean disable) {
		if (disable) {
			// The abilities the unit has now; copied when the first one goes, as only that changes the list.
			List<CAbility> abilities = this.abilities;
			for (int i = 0, n = abilities.size(); i < n; i++) {
				final CAbility ability = abilities.get(i);
				if ((abilities != this.abilities) && !hasOnIt(ability)) {
					// The buff of an ability disabled just before it, which took the buff off.
					continue;
				}
				if (!ability.isRequirementsMet(simulation, this)) {
					ability.setDisabled(true, CAbilityDisableType.REQUIREMENTS);
				}
				if (simulation.getPlayer(this.playerIndex).isAbilityDisabled(ability.getAlias())) {
					ability.setDisabled(true, CAbilityDisableType.PLAYER);
				}
				if (ability.isDisabled() && !this.disabledAbilities.contains(ability)) {
					if (abilities == this.abilities) {
						abilities = new ArrayList<>(this.abilities);
					}
//					System.err.println("Disabling ability: " + ability.getAlias().asStringValue());
					this.disabledAbilities.add(ability);
					ability.onRemove(simulation, this);
					if ((this.orders.currentBehavior != null)
							&& ability.equals(this.orders.currentBehavior.visit(BehaviorAbilityVisitor.INSTANCE))) {
						performDefaultBehavior(simulation);
					}
				}
			}
		} else if (!this.disabledAbilities.isEmpty()) {
			for (final CAbility ability : new ArrayList<>(this.disabledAbilities)) {
				if (ability.isRequirementsMet(simulation, this)) {
					ability.setDisabled(false, CAbilityDisableType.REQUIREMENTS);
				}
				if (!simulation.getPlayer(this.playerIndex).isAbilityDisabled(ability.getAlias())) {
					ability.setDisabled(false, CAbilityDisableType.PLAYER);
				}
			}
			restoreEnabledAbilities(simulation);
		}
		fireCooldownsChangedEvent();
	}

	/**
	 * Puts abilities back that are switched on again. A change of the player's buildings or units takes every ability
	 * off that is switched off at that moment, also one that only a running spell or a script holds.
	 */
	public void restoreEnabledAbilities(final CSimulation simulation) {
		if (this.disabledAbilities.isEmpty()) {
			return;
		}
		for (final CAbility ability : new ArrayList<>(this.disabledAbilities)) {
			returnIfEnabled(simulation, ability);
		}
	}

	/** By identity: buffs compare equal across sources. */
	private boolean hasOnIt(final CAbility ability) {
		for (int i = 0, n = this.abilities.size(); i < n; i++) {
			if (this.abilities.get(i) == ability) {
				return true;
			}
		}
		return false;
	}

	/** Enables an ability its own spell had disabled; a silence may have ended in the meantime without returning it. */
	public void enableAfterOwnSpell(final CSimulation simulation, final CAbility ability) {
		ability.setDisabled(false, CAbilityDisableType.ABILITYINTERNAL);
		returnIfEnabled(simulation, ability);
	}

	private void returnIfEnabled(final CSimulation simulation, final CAbility ability) {
		if (!ability.isDisabled() && this.disabledAbilities.remove(ability)) {
			ability.onAdd(simulation, this);
			startAutocastLooks(simulation, ability);
		}
	}

	/** Whether the unit counts for GetPlayerUnitCount: an illusion and an elemental of Storm, Earth and Fire do not. */
	public boolean isInUnitCount() {
		return !this.leftOutOfUnitCount && !this.illusionState.illusion;
	}

	/** For a unit made without a place in the techtree of its player, such as the image of a hero. */
	public void leaveOutOfTechtree() {
		this.leftOutOfTechtree = true;
	}

	/** For a unit made during the game that stands in the techtree of its player like a trained one. */
	public void countInTechtree(final CSimulation simulation) {
		CUnitProduction.addToTechtree(this, simulation, simulation.getPlayer(this.playerIndex));
	}

	public void leaveOutOfUnitCount() {
		this.leftOutOfUnitCount = true;
	}

	/** The vertex color the game gave the unit, or null while it has its type's tint. */
	public float[] getVertexColor() {
		return this.vertexColor;
	}

	float[] getScriptColor() {
		return this.scriptColor;
	}

	void setScriptColor(final float[] scriptColor) {
		this.scriptColor = scriptColor;
	}

	public void setVertexColor(final float[] vertexColor) {
		this.vertexColor = vertexColor;
		updateShownVertexColor();
	}

	/** The color the unit is seen in: its vertex color with what spells lay on it. */
	public float[] getShownVertexColor() {
		return this.shownVertexColor != null ? this.shownVertexColor : this.vertexColor;
	}

	/** A spell dims the unit by this much until it takes the same part back. Needs a vertex color to be set. */
	void holdSpellAlpha(final float factor) {
		final int count = this.spellAlphas == null ? 0 : this.spellAlphas.length;
		final float[] parts = new float[count + 1];
		if (count > 0) {
			System.arraycopy(this.spellAlphas, 0, parts, 0, count);
		}
		parts[count] = factor;
		this.spellAlphas = parts;
		updateShownVertexColor();
	}

	/** False if no such part is held: a game saved before they were held apart has it in the vertex color. */
	boolean releaseSpellAlpha(final float factor) {
		final int count = this.spellAlphas == null ? 0 : this.spellAlphas.length;
		for (int i = count - 1; i >= 0; i--) {
			if (this.spellAlphas[i] == factor) {
				float[] parts = null;
				if (count > 1) {
					parts = new float[count - 1];
					System.arraycopy(this.spellAlphas, 0, parts, 0, i);
					System.arraycopy(this.spellAlphas, i + 1, parts, i, count - 1 - i);
				}
				this.spellAlphas = parts;
				updateShownVertexColor();
				return true;
			}
		}
		return false;
	}

	boolean isEtherealTint() {
		return this.etherealTint;
	}

	void setEtherealTint(final boolean etherealTint) {
		this.etherealTint = etherealTint;
		updateShownVertexColor();
	}

	private void updateShownVertexColor() {
		if ((this.vertexColor == null) || ((this.spellAlphas == null) && !this.etherealTint)) {
			this.shownVertexColor = null;
			return;
		}
		final float[] shown = this.vertexColor.clone();
		if (this.etherealTint) {
			shown[0] *= RenderUnit.ETHEREAL.r;
			shown[1] *= RenderUnit.ETHEREAL.g;
			shown[2] *= RenderUnit.ETHEREAL.b;
			shown[3] *= RenderUnit.ETHEREAL.a;
		}
		if (this.spellAlphas != null) {
			for (final float part : this.spellAlphas) {
				shown[3] *= part;
			}
		}
		this.shownVertexColor = shown;
	}

	public int getGoldBountyAwardedBase() {
		return (this.typeOverrides != null) && (this.typeOverrides.goldBountyBase != null) ? this.typeOverrides.goldBountyBase
				: this.unitType.getGoldBountyAwardedBase();
	}

	public void setGoldBountyAwardedBase(final int value) {
		typeOverrides().goldBountyBase = value;
	}

	public int getGoldBountyAwardedDice() {
		return (this.typeOverrides != null) && (this.typeOverrides.goldBountyDice != null) ? this.typeOverrides.goldBountyDice
				: this.unitType.getGoldBountyAwardedDice();
	}

	public void setGoldBountyAwardedDice(final int value) {
		typeOverrides().goldBountyDice = value;
	}

	public int getGoldBountyAwardedSides() {
		return (this.typeOverrides != null) && (this.typeOverrides.goldBountySides != null) ? this.typeOverrides.goldBountySides
				: this.unitType.getGoldBountyAwardedSides();
	}

	public void setGoldBountyAwardedSides(final int value) {
		typeOverrides().goldBountySides = value;
	}

	public int getLumberBountyAwardedBase() {
		return (this.typeOverrides != null) && (this.typeOverrides.lumberBountyBase != null) ? this.typeOverrides.lumberBountyBase
				: this.unitType.getLumberBountyAwardedBase();
	}

	public void setLumberBountyAwardedBase(final int value) {
		typeOverrides().lumberBountyBase = value;
	}

	public int getLumberBountyAwardedDice() {
		return (this.typeOverrides != null) && (this.typeOverrides.lumberBountyDice != null) ? this.typeOverrides.lumberBountyDice
				: this.unitType.getLumberBountyAwardedDice();
	}

	public void setLumberBountyAwardedDice(final int value) {
		typeOverrides().lumberBountyDice = value;
	}

	public int getLumberBountyAwardedSides() {
		return (this.typeOverrides != null) && (this.typeOverrides.lumberBountySides != null) ? this.typeOverrides.lumberBountySides
				: this.unitType.getLumberBountyAwardedSides();
	}

	public void setLumberBountyAwardedSides(final int value) {
		typeOverrides().lumberBountySides = value;
	}

	public float getDeathTime() {
		return (this.typeOverrides != null) && (this.typeOverrides.deathTime != null) ? this.typeOverrides.deathTime
				: this.unitType.getDeathTime();
	}

	public void setDeathTime(final float value) {
		typeOverrides().deathTime = value;
	}

	public float getMinimumAttackRange() {
		return (this.typeOverrides != null) && (this.typeOverrides.minimumAttackRange != null) ? this.typeOverrides.minimumAttackRange
				: this.unitType.getMinimumAttackRange();
	}

	public void setMinimumAttackRange(final float value) {
		typeOverrides().minimumAttackRange = value;
	}

	/** The time from the start of a cast to its effect. */
	public float getCastPoint() {
		return (this.typeOverrides != null) && (this.typeOverrides.castPoint != null) ? this.typeOverrides.castPoint
				: this.unitType.getCastPoint();
	}

	public void setCastPoint(final float value) {
		typeOverrides().castPoint = value;
	}

	/** The time a cast goes on after its effect. */
	public float getCastBackswingPoint() {
		return (this.typeOverrides != null) && (this.typeOverrides.castBackswingPoint != null)
				? this.typeOverrides.castBackswingPoint
				: this.unitType.getCastBackswingPoint();
	}

	public void setCastBackswingPoint(final float value) {
		typeOverrides().castBackswingPoint = value;
	}

	public String getArmorType() {
		return (this.typeOverrides != null) && (this.typeOverrides.armorType != null) ? this.typeOverrides.armorType
				: this.unitType.getArmorType();
	}

	public void setArmorType(final String value) {
		typeOverrides().armorType = value;
	}

	public CRegenType getLifeRegenType() {
		return (this.typeOverrides != null) && (this.typeOverrides.lifeRegenType != null) ? this.typeOverrides.lifeRegenType
				: this.unitType.getLifeRegenType();
	}

	public void setLifeRegenType(final CRegenType value) {
		typeOverrides().lifeRegenType = value;
	}

	/** What a script set of an object field that only its getter reads, or null when it set nothing. */
	public Object getScriptField(final int field) {
		return (this.typeOverrides != null) && (this.typeOverrides.scriptFields != null)
				? this.typeOverrides.scriptFields.get(field)
				: null;
	}

	public void setScriptField(final int field, final Object value) {
		final CUnitTypeOverrides overrides = typeOverrides();
		if (overrides.scriptFields == null) {
			overrides.scriptFields = new TreeMap<>();
		}
		overrides.scriptFields.put(field, value);
	}

	private CUnitTypeOverrides typeOverrides() {
		if (this.typeOverrides == null) {
			this.typeOverrides = new CUnitTypeOverrides();
		}
		return this.typeOverrides;
	}

	/** A unit that becomes one of another type has that type's values. */
	void clearTypeOverrides() {
		this.typeOverrides = null;
	}

	/** The model scale the game gave the unit, or null while it has its type's. */
	public Float getScalingOverride() {
		return this.scalingOverride;
	}

	public void setScalingOverride(final Float scalingOverride) {
		this.scalingOverride = scalingOverride;
	}

	public Float getAnimationWalkSpeedOverride() {
		return this.animationWalkSpeedOverride;
	}

	public void setAnimationWalkSpeedOverride(final Float animationWalkSpeedOverride) {
		this.animationWalkSpeedOverride = animationWalkSpeedOverride;
	}

	public Float getAnimationRunSpeedOverride() {
		return this.animationRunSpeedOverride;
	}

	public void setAnimationRunSpeedOverride(final Float animationRunSpeedOverride) {
		this.animationRunSpeedOverride = animationRunSpeedOverride;
	}

	/** The animation speed a script gave the unit, or null while it has given none. */
	public Float getScriptTimeScale() {
		return this.scriptTimeScale;
	}

	public void setScriptTimeScale(final Float scriptTimeScale) {
		this.scriptTimeScale = scriptTimeScale;
	}

	/** The blend time a script gave the unit, or null while it has its type's. */
	public Float getScriptBlendTime() {
		return this.scriptBlendTime;
	}

	public void setScriptBlendTime(final Float scriptBlendTime) {
		this.scriptBlendTime = scriptBlendTime;
	}

	/** The animation properties scripts added (true) or took off (false), in the order to apply them, or null. */
	public Map<String, Boolean> getScriptAnimationProperties() {
		return this.scriptAnimationProperties;
	}

	public void recordScriptAnimationProperties(final String properties, final boolean add) {
		if (this.scriptAnimationProperties == null) {
			this.scriptAnimationProperties = new LinkedHashMap<>();
		}
		// A key put again would keep its old place.
		this.scriptAnimationProperties.remove(properties);
		this.scriptAnimationProperties.put(properties, add);
	}

	public int getTeamColorOverride() {
		return this.teamColorOverride;
	}

	public void setTeamColorOverride(final int teamColorOverride) {
		this.teamColorOverride = teamColorOverride;
	}

	public War3ID getTypeId() {
		SimThreadGuard.assertSim();
		return this.typeId;
	}

	/**
	 * @return facing in DEGREES
	 */
	public float getFacing() {
		SimThreadGuard.assertSim();
		return this.facing;
	}

	/**
	 * The facing GetUnitFacing reads, at the game's time now; see {@link #drawnFacing}. The turn itself goes on as if
	 * nobody had asked, since a script may ask on one computer alone.
	 */
	public float getDrawnFacing(final CSimulation game) {
		return CUnitUpdate.drawnFacingAt(this, game.getDrawnFacingTick());
	}

	/** Lets the drawn facing follow the facing up to the game's time now, before that is changed. */
	void updateDrawnFacing(final CSimulation game) {
		CUnitUpdate.updateDrawnFacing(this, game.getDrawnFacingTick());
	}

	/** Turns the drawn facing at once too, as BlzSetUnitFacingEx does. */
	public void setFacingAndDrawnFacing(final float facing) {
		setFacing(facing);
		this.stats.drawnFacing = this.facing;
		this.stats.drawnTurnVelocity = 0;
	}

	public float getMana() {
		SimThreadGuard.assertSim();
		return this.stats.mana;
	}

	public int getMaximumMana() {
		SimThreadGuard.assertSim();
		return this.stats.maximumMana;
	}

	public int getMaximumLife() {
		SimThreadGuard.assertSim();
		return this.stats.maximumLife;
	}

	/** The maximum life before the max life buffs, which setMaximumLife changes. */
	public int getBaseMaximumLife() {
		return this.stats.baseMaximumLife;
	}

	/** The maximum mana before the max mana buffs, which setMaximumMana changes. */
	public int getBaseMaximumMana() {
		return this.stats.baseMaximumMana;
	}

	public void setTypeId(final CSimulation game, final War3ID typeId, final boolean keepRatios) {
		CUnitTypes.setTypeId(this, game, typeId, keepRatios);
	}

	public void setTypeId(final CSimulation game, final War3ID typeId, final boolean keepRatios,
			final boolean updateArt) {
		CUnitTypes.setTypeId(this, game, typeId, keepRatios, updateArt);
	}

	public void setFacing(final float facing) {
		// java modulo output can be negative, but not if we
		// force positive and modulo again
		this.facing = ((facing % 360) + 360) % 360;
	}

	public void setMana(final float mana) {
		this.stats.mana = mana;
		this.stateNotifier.manaChanged();
		CUnitStats.checkStateEvents(this, false);
	}

	public void setMaximumLife(final int maximumLife) {
		this.stats.baseMaximumLife = maximumLife;
		computeDerivedFields(NonStackingStatBuffType.MAXHPPCT);
		computeDerivedFields(NonStackingStatBuffType.MAXHPGENPCT);
	}

	public void addMaxLifeRelative(final CSimulation game, final int hitPointBonus) {
		final int oldMaximumLife = getMaximumLife();
		final float oldLife = getLife();
		setMaximumLife(this.stats.baseMaximumLife + hitPointBonus);
		keepLifeShare(game, oldLife, oldMaximumLife);
	}

	/** False too for one just made, which has no life yet. */
	public boolean hasEverDied() {
		return this.death.diedTurnTick != Integer.MAX_VALUE;
	}

	/**
	 * The data of its type give it no life and nothing has added any: it counts as dead for the game, but it has never
	 * died, so it is shown as the unit that stands there until its body goes.
	 */
	public boolean isMadeWithoutLife() {
		return (this.stats.maximumLife <= 0) && !hasEverDied() && !this.death.corpse;
	}

	/**
	 * After a change of the maximum: a living unit keeps its share of it, one whose maximum is gone dies of it, and a
	 * dead one stays dead.
	 */
	public void keepLifeShare(final CSimulation game, final float oldLife, final int oldMaximumLife) {
		if ((oldMaximumLife <= 0) && !hasEverDied()) {
			// A type without hit points of its own has only those it is given (Strength, an item, an upgrade), all of them.
			setLife(game, Math.max(0, getMaximumLife()));
		}
		else if (oldLife > 0) {
			// The new maximum has cut the life already; the unit has to be alive still to die of what is set now.
			this.life = oldLife;
			setLife(game, Math.max(0, (oldLife * getMaximumLife()) / oldMaximumLife));
		}
	}

	/**
	 * The owner's handicap scales maximum life at once, as in the original game; life keeps its share of the maximum.
	 */
	public void setHandicap(final float handicap) {
		final float lifeShare = this.stats.maximumLife > 0 ? this.life / this.stats.maximumLife : 1;
		this.handicap = handicap;
		computeDerivedFields(NonStackingStatBuffType.MAXHP);
		this.life = lifeShare * this.stats.maximumLife;
		this.stateNotifier.lifeChanged();
	}

	public void setMaximumMana(final int maximumMana) {
		this.stats.baseMaximumMana = maximumMana;
		computeDerivedFields(NonStackingStatBuffType.MAXMPPCT);
		computeDerivedFields(NonStackingStatBuffType.MAXMPGENPCT);
	}

	/** The mana keeps its share of the maximum; a unit that had no maximum starts without mana. */
	public void addMaxManaRelative(final int manaBonus) {
		final int oldMaximumMana = getMaximumMana();
		final float oldMana = getMana();
		setMaximumMana(this.stats.baseMaximumMana + manaBonus);
		setMana(oldMaximumMana > 0 ? (oldMana / oldMaximumMana) * getMaximumMana() : 0);
	}

	/**
	 * Gives this unit the life, the mana and the maximums of both the other one has now. What the other one's maximums owe
	 * to a script or a buff becomes a part of this unit's own.
	 */
	public void copyLifeAndMana(final CSimulation game, final CUnit other) {
		setMaximumLife(this.stats.baseMaximumLife
				+ Math.round((other.getMaximumLife() - getMaximumLife()) / this.handicap));
		setLife(game, other.getLife());
		setMaximumMana(this.stats.baseMaximumMana + (other.getMaximumMana() - getMaximumMana()));
		setMana(other.getMana());
	}

	public void setSpeed(final float speed) {
		if ((speed >= Integer.MIN_VALUE) && (speed <= Integer.MAX_VALUE)) {
			this.stats.baseSpeed = speed;
		}
		else {
			// A script's division by zero gives no number or an endless one, which no bonus could be worked out from.
			this.stats.baseSpeed = Float.isNaN(speed) ? 0 : speed > 0 ? Integer.MAX_VALUE : Integer.MIN_VALUE;
		}
		computeDerivedFields(NonStackingStatBuffType.MVSPD);
	}

	public void setMinSpeed(final float minSpeed) {
		this.stats.minSpeed = minSpeed;
		computeDerivedFields(NonStackingStatBuffType.MVSPD);
	}

	/**
	 * The unit moves like another type for a time (Polymorph, Hex). Its own base speed is kept as what it has over the
	 * form's, so an upgrade that comes or goes meanwhile counts for both.
	 */
	public void startFormSpeed(final float formSpeed) {
		this.stats.speedOverForm += this.stats.baseSpeed - formSpeed;
		this.stats.formSpeeds++;
		setSpeed(formSpeed);
	}

	/** The base speed from before the form is back. */
	public void endFormSpeed() {
		if (this.stats.formSpeeds == 0) {
			// a game saved in the form before the unit's own speed was kept
			setSpeed(this.unitType.getSpeed());
			return;
		}
		this.stats.formSpeeds--;
		final float over = this.stats.speedOverForm;
		this.stats.speedOverForm = 0;
		setSpeed(this.stats.baseSpeed + over);
	}

	void computeFinalSpeed() {
		this.finalSpeed = Math.max(Math.min(this.stats.baseSpeed + this.stats.speedBonus, speedLimit()), lowestSpeed());
	}

	/**
	 * The gold worker's own pace is no slow: the least speed a slow leaves a unit is multiplied by it like any other, or
	 * a worker whose mine is near the hall could not make its round last.
	 */
	private float lowestSpeed() {
		return this.stats.minSpeed * Math.min(1, 1 + this.nonStackingStatBuffs.value(NonStackingStatBuffType.MVSPDPCT,
				CAbilityHarvest.MINE_SPEED_KEY));
	}

	/**
	 * Measured on 1.29: Wind Walk passes the limit the gameplay constants set for bonuses (a Blademaster of 300 walks at
	 * 510), up to the speed no unit passes. A limit of the unit's own type stays.
	 */
	private float speedLimit() {
		return this.nonStackingStatBuffs.has(NonStackingStatBuffType.MVSPDPCT, "windwalk")
				&& (this.unitType.getMaxSpeed() == 0) && !this.unitType.isBuilding()
						? Math.max(this.stats.maxSpeed, CUnitData.HIGHEST_UNIT_SPEED) : this.stats.maxSpeed;
	}

	public float getSpeed() {
		return this.movement.moveDisabled ? 0 : this.finalSpeed;
	}

	/** The move speed without buffs, items and limits, also while the unit cannot move. */
	public float getBaseSpeed() {
		return this.stats.baseSpeed;
	}

	/** What buffs and items add to the move speed, or take from it. */
	public float getSpeedBonus() {
		return this.stats.speedBonus;
	}

	public boolean update(final CSimulation game) {
		return CUnitUpdate.update(this, game);
	}

	public boolean autoAcquireTargets(final CSimulation game, final boolean disableMove) {
		return CUnitAcquisition.autoAcquireTargets(this, game, disableMove);
	}

	/** Whether the unit would go for the other one by itself, as near as they are, if it looked round. */
	public boolean wouldTake(final CSimulation game, final CUnit target) {
		return CUnitAcquisition.canTakeWithin(game, this, target, this.acquisitionRange);
	}

	/** The attack on a target it could not reach is over: the unit looks for another one only a while later. */
	public void delayNextIdleLook(final CSimulation game, final boolean walked) {
		this.acquisition.idleLookHeldUntilTick = game.getGameTurnTick()
				+ (walked ? CUnitAcquisition.IDLE_ACQUIRE_SCAN_TICKS : CUnitAcquisition.NO_WAY_LOOK_TICKS);
	}

	public void rememberUnreachable(final CSimulation game, final CUnit target) {
		CUnitAcquisition.rememberUnreachable(this, game, target);
	}

	public void rememberCastGivenUp(final CSimulation game, final CUnit target) {
		CUnitAcquisition.rememberCastGivenUp(this, game, target);
	}

	public boolean isCastGivenUp(final CSimulation game, final CUnit target) {
		return CUnitAcquisition.isCastGivenUp(this, game, target);
	}

	public boolean isKnownUnreachable(final CSimulation game, final CUnit target) {
		return CUnitAcquisition.isKnownUnreachable(this, game, target);
	}

	/** Whether the last search for a way to the target found none, and neither has moved far since. */
	public boolean hasFoundNoWayTo(final CUnit target) {
		return CUnitAcquisition.hasFoundNoWayTo(this, target);
	}

	public boolean isIdleLookHeld(final int tick) {
		return tick < this.acquisition.idleLookHeldUntilTick;
	}

	/** To be asked every step by what does not look for attack targets that often. */
	public boolean lookForDueAutocast(final CSimulation game, final boolean disableMove) {
		return CUnitAcquisition.lookForDueAutocast(this, game, disableMove);
	}

	public boolean autoAcquireIdleTargets(final CSimulation game, final boolean disableMove) {
		return CUnitAcquisition.autoAcquireIdleTargets(this, game, disableMove);
	}

	/** Whether a script has told a ghost without a weapon to go for nobody. */
	public void setGhostApproachOff(final boolean off) {
		this.acquisition.ghostApproachOff = off;
	}

	/** What a ghost without a weapon goes for by itself; null for none. */
	public CUnit findEnemyToApproach(final CSimulation game) {
		return CUnitAcquisition.findEnemyToApproach(this, game);
	}

	/** Whether a new unit's first look for targets has come; before it no order of the unit looks for any. */
	public boolean hasMadeFirstLook(final int tick) {
		return tick >= this.acquisition.firstIdleAcquireScanTick;
	}

	void onAttackOrdered(final CSimulation game, final CUnit attacker) {
		CUnitAcquisition.onAttackOrdered(this, game, attacker);
	}

	void tryCreepCast(final CSimulation game) {
		CCreepCasting.tryCreepCast(this, game);
	}

	/** Measured: a unit under Bladestorm still chases its target but never swings; only the whirl hurts. */
	public boolean isWhirlingAttackSuppressed() {
		return getFirstAbilityOfType(CBuffWhirlWindCaster.class) != null;
	}

	/** A computer hero that fought through Bladestorm casts his fight spell the moment it ends. */
	public void markBladestormEnded() {
		this.acquisition.creepCastAfterWhirl = true;
	}

	/** Whether the spell with this order was already cast by the creep rules and is cast only once. */
	public boolean hasCastOnce(final int orderId) {
		return (this.acquisition.creepCastOnce != null) && this.acquisition.creepCastOnce.contains(orderId);
	}

	/** The unit whose hit this one answers with a spell now, if any; asking takes it. */
	public CUnit takeHitCastSource(final int tick) {
		final CUnit source = ((tick - this.aggro.hitCastTick) <= 1) ? this.aggro.hitCastSource : null;
		this.aggro.hitCastSource = null;
		return source;
	}

	public void markCastOnce(final int orderId) {
		if (this.acquisition.creepCastOnce == null) {
			this.acquisition.creepCastOnce = new LinkedHashSet<>();
		}
		this.acquisition.creepCastOnce.add(orderId);
	}

	public boolean autoAcquireAttackTargets(final CSimulation game, final boolean disableMove) {
		return CUnitAcquisition.autoAcquireAttackTargets(this, game, disableMove);
	}

	public boolean autoAcquireAttackTargetsInOwnRange(final CSimulation game, final boolean disableMove) {
		return CUnitAcquisition.autoAcquireAttackTargetsInOwnRange(this, game, disableMove);
	}

	/** See {@link CUnitAcquisition#turnToHero}. */
	public boolean turnToHero(final CSimulation game, final CUnit current) {
		return CUnitAcquisition.turnToHero(this, game, current);
	}

	public boolean reacquireBetterTarget(final CSimulation game, final CUnit current, final boolean disableMove) {
		return CUnitAcquisition.reacquireBetterTarget(this, game, current, disableMove);
	}

	public boolean acquirePriorityAttackTarget(final CSimulation game, final boolean disableMove) {
		return CUnitAcquisition.acquirePriorityAttackTarget(this, game, disableMove);
	}

	/**
	 * Kinds of enemies (air, ground, structure) this unit acquires first when it looks for something to attack;
	 * null for no preference (Prioritize).
	 */
	public void setPriorityAttackTargets(final EnumSet<CTargetType> priorityAttackTargets) {
		this.priorityAttackTargets = priorityAttackTargets;
	}

	public EnumSet<CTargetType> getPriorityAttackTargets() {
		return this.priorityAttackTargets;
	}

	public static boolean isPriorityAttackTarget(final CUnit unit, final EnumSet<CTargetType> priorityTargets) {
		return CUnitAcquisition.isPriorityAttackTarget(unit, priorityTargets);
	}

	/** Infinite for a corpse that never decays: its decay animation then holds its first frame. */
	/** How long the body takes to lose its flesh; endless for a corpse its Graveyard keeps. */
	public float getFleshDecayTime(final CSimulation game) {
		return this.death.lastingCorpse ? Float.POSITIVE_INFINITY : game.getGameplayConstants().getDecayTime();
	}

	public float getEndingDecayTime(final CSimulation game) {
		if (this.death.lastingCorpse) {
			return Float.POSITIVE_INFINITY;
		}
		if (isBuilding()) {
			return game.getGameplayConstants().getStructureDecayTime();
		}
		if (this.unitType.isHero()) {
			return game.getGameplayConstants().getDissipateTime();
		}
		return game.getGameplayConstants().getBoneDecayTime();
	}

	public void order(final CSimulation game, final COrder order, final boolean queue) {
		CUnitOrders.order(this, game, order, queue);
	}

	public void order(final CSimulation game, final COrder order, final boolean queue, final boolean autoOrder) {
		CUnitOrders.order(this, game, order, queue, autoOrder);
	}

	/**
	 * BlzUnitInterruptAttack, measured: an attack in progress stops and the order is gone, as after a stop; the unit
	 * then picks a target again by itself and the attack cooldown keeps running.
	 */
	public void interruptAttack(final CSimulation game) {
		if (isDead() || (this.orders.currentBehavior == null)
				|| (this.orders.currentBehavior.getBehaviorCategory() != CBehaviorCategory.ATTACK)) {
			return;
		}
		order(game, new COrderNoTarget(this.playerIndex, 0, OrderIds.stop, false), false);
		this.orders.lastStartedOrder = null;
	}

	/** Ends the walk the unit is on, if it is on one, with the orders waiting behind it. */
	public void endWalk(final CSimulation game) {
		if ((this.orders.currentBehavior != null) && (this.orders.currentBehavior == this.moveBehavior)) {
			clearQueuedOrders(game);
			setDefaultBehavior(this.stopBehavior);
			beginBehavior(game, endOrderAtOnce(), true);
		}
	}

	/** For an order that is carried out as it begins: the unit has none then and stands. */
	public CBehavior endOrderAtOnce() {
		this.orders.lastStartedOrder = null;
		return this.orders.currentBehavior == null ? null : this.stopBehavior;
	}

	/** Whether the unit carries out the order with the ability after what scripts did in its events. */
	public boolean goesOnWithOrder(final COrder order, final CAbility ability) {
		return CUnitOrders.goesOnWithOrder(this, order, ability);
	}

	/** For an order whose turn has come and whose ability the unit no longer has. */
	public CBehavior beginWithPresentAbility(final CSimulation game, final COrder order, final AbilityTarget target,
			final boolean autoOrder) {
		return CUnitOrders.beginWithPresentAbility(this, game, order, target, autoOrder);
	}

	public boolean order(final CSimulation simulation, final int orderId, final AbilityTarget target) {
		return CUnitOrders.order(this, simulation, orderId, target);
	}

	/** An order of the unit's own ability, carried out like the first id but told and shown as the second. */
	public boolean orderShownAs(final CSimulation simulation, final int orderId, final int shownId,
			final AbilityTarget target) {
		return CUnitOrders.orderShownAs(this, simulation, orderId, shownId, target);
	}
	public boolean order(final CSimulation simulation, final int orderId, final AbilityTarget target,
			final boolean autoOrder) {
		return CUnitOrders.order(this, simulation, orderId, target, autoOrder);
	}

	public CBehavior getCurrentBehavior() {
		return this.orders.currentBehavior;
	}

	public List<CAbility> getAbilities() {
		SimThreadGuard.assertSim();
		return this.abilities;
	}

	public <T> T getAbility(final CAbilityVisitor<T> visitor) {
		for (int i = 0, n = this.abilities.size(); i < n; i++) {
			final CAbility ability = this.abilities.get(i);
			final T visited = ability.visit(visitor);
			if (visited != null) {
				return visited;
			}
		}
		return null;
	}

	/** The first ability of the class that is not switched off for good. */
	public <T extends CAbility> T getFirstAbilityOfType(final Class<T> cAbilityClass) {
		for (int i = 0, n = this.abilities.size(); i < n; i++) {
			final CAbility ability = this.abilities.get(i);
			if (cAbilityClass.isAssignableFrom(ability.getClass()) && !ability.isSwitchedOff()) {
				return (T) ability;
			}
		}
		return null;
	}

	public void setCooldownEndTime(final int cooldownEndTime) {
		this.cooldownEndTime = cooldownEndTime;
	}

	public int getCooldownEndTime() {
		return this.cooldownEndTime;
	}

	@Override
	public float getFlyHeight() {
		SimThreadGuard.assertSim();
		return this.placement.flyHeight;
	}

	public void setFlyHeight(final float flyHeight) {
		this.placement.flyHeight = flyHeight;
	}

	/**
	 * Measured on 1.29: a script reads the height the unit is going to have from the order to change its form on, while
	 * it still rises or sinks to it.
	 */
	public float getScriptFlyHeight() {
		final AltitudeAdjustmentTimer change = this.placement.formHeightChange;
		return change != null ? change.getTargetHeight() : getFlyHeight();
	}

	public void beginFormHeightChange(final AltitudeAdjustmentTimer change) {
		this.placement.formHeightChange = change;
	}

	public void endFormHeightChange() {
		this.placement.formHeightChange = null;
	}

	public boolean isFormHeightChanging() {
		return this.placement.formHeightChange != null;
	}

	void dropFormHeightChange(final CSimulation game) {
		if (this.placement.formHeightChange != null) {
			this.placement.formHeightChange.drop(game);
			this.placement.formHeightChange = null;
		}
	}

	public float getTurnRate() {
		return this.placement.turnRate;
	}

	public void setTurnRate(final float turnRate) {
		this.placement.turnRate = turnRate;
	}

	public float getPropWindow() {
		return this.placement.propWindow;
	}

	public void setPropWindow(final float propWindow) {
		this.placement.propWindow = propWindow;
	}

	public void markWalked(final int gameTurnTick) {
		this.lastWalkTick = gameTurnTick;
	}

	/**
	 * What the unit still has to walk of the last step at the time the current timer expired. A step moves every unit at
	 * once and then runs the timers that expired inside it; in 1.29 a unit walks on between the steps, so a script sees
	 * it on its way, not where the step ends (a map's 0.005 s timer reads a new place every time).
	 */
	public float getStepRestX(final CSimulation game) {
		return this.lastStepTick == (game.getGameTurnTick() - 1) ? this.lastStepX * game.getStepRest() : 0;
	}

	public float getStepRestY(final CSimulation game) {
		return this.lastStepTick == (game.getGameTurnTick() - 1) ? this.lastStepY * game.getStepRest() : 0;
	}

	/** Measured on 1.29: a stop, a pause or a new place given by a script holds the unit where it is on its way. */
	void haltStep(final CSimulation game) {
		final float restX = getStepRestX(game);
		final float restY = getStepRestY(game);
		if ((restX != 0) || (restY != 0)) {
			setPoint(getX() - restX, getY() - restY, game.getWorldCollision(), game.getRegionManager());
		}
	}

	/**
	 * Whether the unit stepped forward along a move in the last ticks. Pathing goes through walking units (they will be
	 * gone by the time it gets there); a unit that waited a few ticks counts as standing.
	 */
	public int getLastWalkTick() {
		return this.lastWalkTick;
	}

	public boolean isWalking(final int gameTurnTick) {
		return (gameTurnTick - this.lastWalkTick) <= 2;
	}

	public int getSlot() {
		return this.slot;
	}

	public void setSlot(final int slot) {
		this.slot = slot;
	}

	/** Counts the units a simulation made; of units tied for a target the one made last is looked at first. */
	public int getCreationOrder() {
		return this.creationOrder;
	}

	/** Sorts the unit made first first; a handle id says nothing about it, as a later unit gets that of one gone. */
	public static int compareCreation(final CUnit a, final CUnit b) {
		// units of a save from before they were counted have no number
		return a.creationOrder != b.creationOrder ? Integer.compare(a.creationOrder, b.creationOrder)
				: Integer.compare(a.getHandleId(), b.getHandleId());
	}

	public void setCreationOrder(final int creationOrder) {
		this.creationOrder = creationOrder;
	}

	public int getPlayerIndex() {
		SimThreadGuard.assertSim();
		return this.playerIndex;
	}

	public void setPlayerIndex(final CSimulation simulation, final int playerIndex, final boolean changeColor) {
		if (!changeColor) {
			keepShownTeamColor(simulation, playerIndex);
		}
		// Also when the mark is its own player: a save of an older version can have it on that player's list.
		simulation.getPlayer(this.attackFogMod.getPlayerIndex()).removeFogModifer(simulation, this.attackFogMod);
		// Its own player is the mark of a unit revealed to nobody.
		this.attackFogMod.setPlayerIndex(playerIndex);
		final int previousPlayerIndex = this.playerIndex;
		this.playerIndex = playerIndex;
		initSightCap(simulation);
		simulation.getWorldCollision().ownerChanged();
		if (changeColor) {
			simulation.changeUnitColor(this, playerIndex);
		}
		this.computeUnitState(simulation, StateModBuffType.FALSE_OWNERSHIP);
		CUnitOwnership.creepOwnerChanged(this, simulation, previousPlayerIndex);
	}

	/** A unit given away without its color changing keeps the color it shows; a saved game must know it is no longer its owner's. */
	void keepShownTeamColor(final CSimulation simulation, final int newPlayerIndex) {
		if ((this.teamColorOverride == -1) && (newPlayerIndex != this.playerIndex)) {
			this.teamColorOverride = simulation.getPlayer(this.playerIndex).getColor();
		}
	}

	/** Notes that a spell of its new owner's units (Charm, Control Magic, Possession, Animate Dead) took the unit now. */
	public void markTakenBySpell(final CSimulation simulation) {
		this.spellOwnerChangeStep = simulation.getGameTurnTick();
	}

	/** Measured: a unit that a spell takes (Charm, Possession, Devour) tells of a stop order it did not get. */
	public void fireStopOrderEvents(final CSimulation simulation) {
		if (!isDead() && !this.removedFromGame) {
			fireOrderEvents(simulation, new COrderNoTarget(this.playerIndex, 0, OrderIds.stop, false));
		}
	}

	/** The game step a spell last gave the unit to another player, -1 for never. */
	public int getSpellOwnerChangeStep() {
		return this.spellOwnerChangeStep;
	}

	public void changeOwner(final CSimulation simulation, final int newPlayerIndex, final boolean changeColor) {
		CUnitOwnership.changeOwner(this, simulation, newPlayerIndex, changeColor);
	}

	public void setRescuable(final int byPlayerIndex, final boolean rescuable) {
		final int bit = 1 << byPlayerIndex;
		if (rescuable) {
			this.rescue.rescuableByPlayers |= bit;
			this.rescue.unrescuableByPlayers &= ~bit;
		}
		else {
			this.rescue.unrescuableByPlayers |= bit;
			this.rescue.rescuableByPlayers &= ~bit;
		}
	}

	public void setRescueRange(final float rescueRange) {
		this.rescue.rescueRange = rescueRange;
	}

	public boolean isRescuableBy(final CSimulation simulation, final int byPlayerIndex) {
		return CUnitOwnership.isRescuableBy(this, simulation, byPlayerIndex);
	}

	void checkRescue(final CSimulation simulation) {
		CUnitOwnership.checkRescue(this, simulation);
	}

	public int getFakePlayerIndex() {
		return this.fakePlayerIndex;
	}

	public void setStartCreation(final int index, final int[] typeLastIndex) {
		this.startCreationIndex = index;
		this.startTypeLastIndex = typeLastIndex;
	}

	public boolean isMadeBeforeStart() {
		return this.startTypeLastIndex != null;
	}

	public int getStartCreationIndex() {
		return this.startCreationIndex;
	}

	public int getStartTypeLastIndex() {
		return this.startTypeLastIndex[0];
	}

	public CUnitType getUnitType() {
		SimThreadGuard.assertSim();
		return this.unitType;
	}

	public void setCollisionRectangle(final Rectangle collisionRectangle) {
		this.placement.collisionRectangle = collisionRectangle;
	}

	public Rectangle getCollisionRectangle() {
		return this.placement.collisionRectangle;
	}

	public void setX(final float newX, final CWorldCollision collision, final CRegionManager regionManager) {
		final float prevX = getX();
		setX(newX);
		collision.translate(this, newX - prevX, 0);
		CUnitPlacement.checkRegionEvents(this, regionManager);
	}

	public void setY(final float newY, final CWorldCollision collision, final CRegionManager regionManager) {
		final float prevY = getY();
		setY(newY);
		collision.translate(this, 0, newY - prevY);
		CUnitPlacement.checkRegionEvents(this, regionManager);
	}

	/** Puts the unit where it can start to walk from: beside others it stands on, or off closed ground when that is near. */
	public void placeToWalk(final CSimulation game) {
		CUnitPlacement.placeToWalk(this, game);
	}

	public void setPointAndCheckUnstuck(final float newX, final float newY, final CSimulation game) {
		CUnitPlacement.setPointAndCheckUnstuck(this, newX, newY, game);
	}

	public void placeOnGround(final CSimulation game, final float fromX, final float fromY) {
		CUnitPlacement.placeOnGround(this, game, fromX, fromY);
	}

	public void landOnClosestGround(final CSimulation game, final float collisionSize) {
		CUnitPlacement.landOnClosestGround(this, game, collisionSize);
	}

	public float[] findFreePoint(final float x, final float y, final CSimulation game) {
		return CUnitPlacement.findFreePoint(this, x, y, game);
	}

	/** Moves a unit that has no movement of its own off ground a walking unit could not stand on. */
	public void standBesideUnwalkableGround(final CSimulation game) {
		final float size = getUnitType().getCollisionSize();
		if (!game.getPathingGrid().isPathable(getX(), getY(), MovementType.FOOT, size)) {
			final float[] free = CUnitPlacement.findNearestFreeCell(this, getX(), getY(), game, size,
					MovementType.FOOT);
			setPoint(free[0], free[1], game.getWorldCollision(), game.getRegionManager());
			game.unitRepositioned(this);
		}
	}

	/** Where this unit would stand put at the point with the cells up to skipCells round the point's own taken; null when none is free. */
	public float[] findFreePointBeyond(final float x, final float y, final CSimulation game, final int skipCells) {
		return CUnitPlacement.findFreePointBeyond(this, x, y, game, skipCells);
	}

	public void walkTo(final float newX, final float newY, final CWorldCollision collision,
			final CRegionManager regionManager, final int gameTurnTick) {
		final boolean sameStep = this.lastStepTick == gameTurnTick;
		final float stepX = (newX - getX()) + (sameStep ? this.lastStepX : 0);
		final float stepY = (newY - getY()) + (sameStep ? this.lastStepY : 0);
		setPoint(newX, newY, collision, regionManager);
		this.lastStepX = stepX;
		this.lastStepY = stepY;
		this.lastStepTick = gameTurnTick;
	}

	/** Whether its last change of place took the unit into no region and out of none, so that no trigger ran for it. */
	public boolean staysInItsRegions() {
		return (this.containingRegions.isEmpty() && this.priorContainingRegions.isEmpty())
				|| this.containingRegions.equals(this.priorContainingRegions);
	}

	/** The unit is where it is to be: nothing of its last step is still to be walked (see getStepRestX). */
	public void clearStepDistance() {
		this.lastStepTick = Integer.MIN_VALUE / 2;
	}

	public void setPoint(final float newX, final float newY, final CWorldCollision collision,
			final CRegionManager regionManager) {
		CUnitPlacement.setPoint(this, newX, newY, collision, regionManager);
	}

	/**
	 * Measured on 1.29: the enter and leave events of a unit placed by a script (SetUnitX, SetUnitY, SetUnitPosition)
	 * fire on a later game tick, each of them, so leaving and re-entering a region in one tick fires both.
	 */
	public void setRegionEventsDeferred(final boolean deferred) {
		this.regionEventsDeferred = deferred;
	}

	void dispatchRegionEvent(final CRegionManager regionManager, final CRegion region, final boolean enter) {
		CUnitPlacement.dispatchRegionEvent(this, regionManager, region, enter);
	}

	/** The enter events of a unit that is being created wait for the next tick, see {@code setLateCreationRegionEvents}. */
	void setRegionEventsSnapshot(final boolean snapshot) {
		this.regionEventsDeferred = snapshot;
		this.regionEventsSnapshot = snapshot;
	}

	void setRegionEventsLate(final boolean late) {
		this.regionEventsDeferred = late;
		this.regionEventsLate = late;
	}

	static final class PendingRegionEvent {
		final CRegion region;
		final boolean enter;
		/** The enter triggers the region had when the event was queued, or null to take the region's at delivery. */
		final List<CRegionTriggerEnter> triggers;

		PendingRegionEvent(final CRegion region, final boolean enter) {
			this(region, enter, null);
		}

		PendingRegionEvent(final CRegion region, final boolean enter, final List<CRegionTriggerEnter> triggers) {
			this.region = region;
			this.enter = enter;
			this.triggers = triggers;
		}
	}

	public EnumSet<CUnitClassification> getClassifications() {
		return this.classifications;
	}

	public boolean addClassification(final CUnitClassification unitClassification) {
		return this.classifications.add(unitClassification);
	}

	public float getDefense() {
		return this.defenseState.currentDefense;
	}

	@Override
	public float getImpactZ() {
		return this.unitType.getImpactZ();
	}

	public double angleTo(final AbilityTarget target) {
		final double dx = target.getX() - getX();
		final double dy = target.getY() - getY();
		return StrictMath.atan2(dy, dx);
	}

	public double distance(final AbilityTarget target) {
		double dx = StrictMath.abs(target.getX() - getX());
		double dy = StrictMath.abs(target.getY() - getY());
		final float thisCollisionSize = this.unitType.getCollisionSize();
		float targetCollisionSize;
		if (target instanceof CUnit) {
			final CUnitType targetUnitType = ((CUnit) target).getUnitType();
			targetCollisionSize = targetUnitType.getCollisionSize();
		} else {
			targetCollisionSize = 0; // TODO destructable collision size here
		}
		if (dx < 0) {
			dx = 0;
		}
		if (dy < 0) {
			dy = 0;
		}

		double groundDistance = StrictMath.sqrt((dx * dx) + (dy * dy)) - thisCollisionSize - targetCollisionSize;
		if (groundDistance < 0) {
			groundDistance = 0;
		}
		return groundDistance;
	}

	@Override
	public double distance(final float x, final float y) {
		return distance((double) x, (double) y);
	}

	public double distance(final double x, final double y) {
		double dx = Math.abs(x - getX());
		double dy = Math.abs(y - getY());
		final float thisCollisionSize = this.unitType.getCollisionSize();
		if (dx < 0) {
			dx = 0;
		}
		if (dy < 0) {
			dy = 0;
		}

		double groundDistance = StrictMath.sqrt((dx * dx) + (dy * dy)) - thisCollisionSize;
		if (groundDistance < 0) {
			groundDistance = 0;
		}
		return groundDistance;
	}

	public boolean checkForMiss(final CSimulation simulation, final CUnit source, final boolean isAttack,
			final boolean isRanged, final CAttackType attackType, final CDamageType damageType, final float damage,
			final float bonusDamage) {
		return CUnitDamage.checkForMiss(this, simulation, source, isAttack, isRanged, attackType, damageType, damage, bonusDamage);
	}

	public boolean checkForAttackProjReaction(final CSimulation simulation, final CUnit source,
			final CAttackProjectile projectile) {
		return CUnitDamage.checkForAttackProjReaction(this, simulation, source, projectile);
	}

	public boolean checkForAbilityProjReaction(final CSimulation simulation, final CUnit source,
			final CProjectile projectile) {
		return CUnitDamage.checkForAbilityProjReaction(this, simulation, source, projectile);
	}

	public boolean checkForAbilityEffectReaction(final CSimulation simulation, final CUnit source,
			final CAbility ability) {
		return CUnitDamage.checkForAbilityEffectReaction(this, simulation, source, ability);
	}

	public CUnitAttackSettings checkForAttackPreLaunchModification(final CSimulation simulation,
			final AbilityTarget target, final CUnitAttack attack, final CUnitAttackSettings settings) {
		return CUnitDamage.checkForAttackPreLaunchModification(this, simulation, target, attack, settings);
	}

	public CUnitAttackSettings checkForAttackModification(final CSimulation simulation, final AbilityTarget target,
			final CUnitAttack attack, final CUnitAttackSettings settings) {
		return CUnitDamage.checkForAttackModification(this, simulation, target, attack, settings);
	}

	public boolean isImmuneToDamage(final CSimulation simulation, final CDamageFlags flags,
			final CAttackType attackType, final CDamageType damageType) {
		return CUnitDamage.isImmuneToDamage(this, simulation, flags, attackType, damageType);
	}

	public void fireAcquiredTargetEvents(final CSimulation simulation, final CUnit target) {
		CUnitEvents.fireAcquiredTargetEvents(this, simulation, target);
	}

	public void fireAttackedEvents(final CSimulation simulation, final CUnit attacker) {
		CUnitEvents.fireAttackedEvents(this, simulation, attacker);
	}

	@Override
	public float damage(final CSimulation simulation, final CUnit source, final CDamageFlags flags,
			final CAttackType attackType, final CDamageType damageType, final String weaponSoundType,
			final float damage) {
		return CUnitDamage.damage(this, simulation, source, flags, attackType, damageType, weaponSoundType, damage);
	}

	@Override
	public float damage(final CSimulation simulation, final CUnit source, final CDamageFlags flags,
			final CAttackType attackType, final CDamageType damageType, final String weaponSoundType,
			final float damage, final float bonusDamage) {
		return CUnitDamage.damage(this, simulation, source, flags, attackType, damageType, weaponSoundType, damage, bonusDamage);
	}

	/** A script let the creep sleep: at night an idle one is asleep at once. */
	public void updateNightSleep(final CSimulation game) {
		CUnitUpdate.sleepAtOnce(this, game);
	}

	public boolean isNaturallyAsleep() {
		return this.acquisition.naturalSleep != null;
	}

	public int getLastHurtTick() {
		return this.aggro.lastHurtTick;
	}

	/**
	 * Stunned or put to sleep by a spell. 1.29: such a unit's current
	 * order reads stunned, a creep in its night sleep reads 0.
	 */
	public boolean isStunnedBySpell() {
		for (final StateModBuff buff : this.stateModBuffs) {
			if ((buff != this.acquisition.naturalSleep) && (buff.getValue() != 0)
					&& ((buff.getBuffType() == StateModBuffType.STUN)
							|| (buff.getBuffType() == StateModBuffType.SLEEPING))) {
				return true;
			}
		}
		return false;
	}

	/** Whether the unit may fall asleep at night: its type's setting until a trigger sets it (UnitAddSleep). */
	public boolean canSleep() {
		return this.canSleepOverride == null ? this.unitType.isCanSleep() : this.canSleepOverride;
	}

	public void setCanSleep(final boolean canSleep) {
		if (canSleep && !canSleep()) {
			this.acquisition.nextStructureScanTick = 0;
		}
		this.canSleepOverride = canSleep;
	}

	public void wakeFromNaturalSleep(final CSimulation game) {
		CUnitUpdate.wakeFromNaturalSleep(this, game);
	}

	/** Called for help or UnitWakeUp: wakes the creep and keeps it awake for a while even if it already was. */
	public void wakeUp(final CSimulation game) {
		this.acquisition.lastWakeTick = game.getGameTurnTick();
		// Measured (1.29): a creep that was awake gets no new opening cast from a call; its age goes on.
		if (this.acquisition.naturalSleep != null) {
			this.acquisition.creepCastOpeningTick = game.getGameTurnTick() + CCreepCastAbility.OPENING_CAST_DELAY_TICKS;
			this.acquisition.creepCastOpened = false;
			this.acquisition.creepCastBeatOrigin = Integer.MIN_VALUE;
		}
		wakeFromNaturalSleep(game);
	}

	public void onCreatedNightSleep(final CSimulation game) {
		CUnitUpdate.onCreatedNightSleep(this, game);
	}

	/** A guarding unit (a creep at its camp) goes back to its spot like the original game's creeps do. */
	public void setGuardPosition(final float x, final float y) {
		this.aggro.guarding = true;
		this.aggro.guardPositionRemoved = false;
		this.aggro.guardX = x;
		this.aggro.guardY = y;
	}

	/**
	 * Measured on 1.29: a computer player's AI leaves a unit whose guard position a script removed alone (it does not
	 * send it to work, to a guard post or into a captain), also when the call came after the AI started.
	 */
	public void removeGuardPosition() {
		this.aggro.guarding = false;
		this.aggro.guardPositionRemoved = true;
	}

	public boolean isGuardPositionRemoved() {
		return this.aggro.guardPositionRemoved;
	}

	public boolean isGuarding() {
		return this.aggro.guarding;
	}

	public float getGuardX() {
		return this.aggro.guardX;
	}

	public float getGuardY() {
		return this.aggro.guardY;
	}

	static int secondsToTicks(final float seconds) {
		return CTimer.wholeSteps(seconds);
	}

	public boolean isIdleForAttack() {
		return CUnitAggro.isIdleForAttack(this);
	}

	void queueAttackBack(final CSimulation simulation, final CUnit source, final boolean wasHit,
			final boolean help) {
		CUnitAggro.queueAttackBack(this, simulation, source, wasHit, help);
	}

	public boolean isFleeing() {
		return CUnitAggro.isFleeing(this);
	}

	boolean isCritter() {
		return CUnitAggro.isCritter(this);
	}

	/**
	 * Measured on 1.29: a unit stays a wanderer once it was given Wander, also after the ability is removed.
	 */
	public void markWanderer() {
		this.aggro.wanderer = true;
	}

	public boolean isWanderer() {
		return this.aggro.wanderer;
	}

	public void onTargetedBySpell(final CSimulation simulation, final CUnit caster) {
		CUnitAggro.onTargetedBySpell(this, simulation, caster);
	}

	public void fireSpellHitEvent(final CSimulation simulation, final CUnit caster) {
		CUnitDamage.fireSpellHitEvent(this, simulation, caster);
	}

	public void onSpellMissileLaunched(final CUnit caster) {
		CUnitAggro.onSpellMissileLaunched(this, caster);
	}

	public void raiseSpellEffectHitEvents(final CSimulation simulation, final CUnit caster, final int count) {
		CUnitAggro.raiseSpellEffectHitEvents(this, simulation, caster, count);
	}

	void onSpellEffect(final CSimulation simulation, final CUnit caster, final CAbility ability) {
		CUnitAggro.onSpellEffect(this, simulation, caster, ability);
	}

	void alertCreeps(final CSimulation simulation, final CUnit target) {
		CUnitAggro.alertCreeps(this, simulation, target);
	}

	/** The idle creeps near a shop come for the unit that bought there. */
	public static void alertCreepsToPurchase(final CSimulation simulation, final CUnit shop, final float range,
			final CUnit target, final CUnit buyer) {
		CUnitAggro.alertCreepsToPurchase(simulation, shop.getX(), shop.getY(),
				range + shop.getUnitType().getCollisionSize(), target, buyer);
	}

	boolean answerAlert(final CSimulation simulation, final CUnit target) {
		return CUnitAggro.answerAlert(this, simulation, target);
	}

	public void joinCreepCamp(final CSimulation simulation) {
		CUnitAggro.joinCreepCamp(this, simulation);
	}

	static final class CreepCamp {
		final List<CUnit> members = new ArrayList<>();

		CUnit founder() {
			while (!this.members.isEmpty()) {
				final CUnit first = this.members.get(0);
				if (!first.isDead() && !first.isRemovedFromGame() && (first.aggro.creepCamp == this)) {
					return first;
				}
				this.members.remove(0);
			}
			return null;
		}
	}

	List<CUnit> helpersInRange(final CSimulation simulation, final float radius) {
		return CUnitAggro.helpersInRange(this, simulation, radius);
	}

	/** The footprint of a hidden structure, taken out of the pathing map; null when it has none or is not hidden. */
	public com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.RemovablePathingMapInstance suspendHiddenFootprint() {
		final com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.RemovablePathingMapInstance instance = this.placement.pathingInstance;
		if (this.hidden && (instance != null)) {
			instance.remove();
			return instance;
		}
		return null;
	}

	/** What a structure blocks of the pathing map, or null. */
	public com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.RemovablePathingMapInstance getPathingInstance() {
		return this.placement.pathingInstance;
	}

	public void killPathingInstance() {
		if (this.placement.pathingInstance != null) {
			this.placement.pathingInstance.remove();
			this.placement.pathingInstance = null;
		}
	}

	public void kill(final CSimulation simulation) {
		CUnitDeath.kill(this, simulation);
	}

	public boolean canReach(final AbilityTarget target, final float range) {
		return CUnitPlacement.canReach(this, target, range);
	}

	/**
	 * Whether a spell cast on the target can begin. Measured on 1.29: a point is in range once its distance to the
	 * caster's centre is within the cast range (a Paladin plants a mine 100 from the point, a Tauren Chieftain starts
	 * Blizzard 788 from it); a unit's range is counted between the edges, and units without a size reach each other
	 * from half a cell. A cast of no range on a building begins once the caster's cells touch the building's, at a
	 * corner too, on whichever side of it: an Acolyte sacrifices itself from all eight.
	 */
	public boolean canCastReach(final AbilityTarget target, final float range) {
		if (target instanceof AbilityPointTarget) {
			return distanceSquaredNoCollision(target.getX(), target.getY()) <= (range * range);
		}
		if ((range <= 0) && (target instanceof CUnit) && ((CUnit) target).isBuilding()
				&& isBesideBuilding((CUnit) target)) {
			return true;
		}
		return canReach(target, range) || (distanceSquaredNoCollision(target.getX(),
				target.getY()) <= (MIN_CAST_REACH * MIN_CAST_REACH));
	}

	/** {@link #canCastReach} as if the target, not a standing building, were at the place. */
	public boolean canCastReachAt(final CUnit target, final float x, final float y, final float range) {
		return ((distance(x, y) - target.getUnitType().getCollisionSize()) <= range)
				|| (distanceSquaredNoCollision(x, y) <= (MIN_CAST_REACH * MIN_CAST_REACH));
	}

	public boolean canReachByFootprint(final CUnit target, final PathingGrid pathingGrid, final float range) {
		return CUnitPlacement.canReachByFootprint(this, target, pathingGrid, range);
	}

	public boolean canReach(final float x, final float y, final float range) {
		return CUnitPlacement.canReach(this, x, y, range);
	}

	/** Whether the cells of the other one, unit or building, touch those this unit stands on, at a corner too. */
	public boolean isFootprintBeside(final CUnit other, final PathingGrid pathingGrid) {
		return CUnitPlacement.isFootprintBeside(this, other, pathingGrid);
	}

	public boolean isFootprintBeside(final CDestructable other) {
		return CUnitPlacement.isFootprintBeside(this, other);
	}

	public boolean isBesideBuilding(final CUnit building) {
		return CUnitPlacement.isBesideBuilding(this, building);
	}

	public boolean canReachToPathing(final float range, final float rotationForPathing,
			final ArgbImage buildingPathingPixelMap, final float targetX, final float targetY) {
		return CUnitPlacement.canReachToPathing(this, range, rotationForPathing, buildingPathingPixelMap, targetX, targetY);
	}

	public boolean canReachToPathingTouching(final float rotationForPathing, final ArgbImage buildingPathingPixelMap,
			final float targetX, final float targetY) {
		return CUnitPlacement.canReachToPathingTouching(this, rotationForPathing, buildingPathingPixelMap, targetX,
				targetY);
	}

	public void addStateListener(final CUnitStateListener listener) {
		if (this.removedFromGame) {
			return;
		}
		this.stateListenersUpdates.add(new StateListenerUpdate(listener, StateListenerUpdateType.ADD));
	}

	public void removeStateListener(final CUnitStateListener listener) {
		if (this.removedFromGame) {
			return;
		}
		this.stateListenersUpdates.add(new StateListenerUpdate(listener, StateListenerUpdateType.REMOVE));
	}

	/** The screen's listeners not yet subscribed when a save was written: the save left them out. */
	public void forgetUnsavedStateListeners() {
		this.stateListenersUpdates.removeIf(update -> update.listener == null);
	}

	public boolean isCorpse() {
		return this.death.corpse;
	}

	public boolean isIllusion() {
		return this.illusionState.illusion;
	}

	public float getIllusionDamageDealtFactor() {
		return this.illusionState.illusionDamageDealtFactor;
	}

	/**
	 * The level scripts read for an ability the illusion lost, 0 if it never had it. Measured on 1.29: such abilities
	 * do nothing and refuse their orders but still read as present.
	 */
	public int getIllusionAbilityLevel(final int rawcode) {
		final Integer level = this.illusionState.illusionAbilityLevels.get(rawcode);
		return level == null ? 0 : level;
	}

	public void makeIllusion(final CSimulation simulation, final float damageDealtFactor,
			final float damageTakenFactor, final War3ID buffId) {
		CUnitTypes.makeIllusion(this, simulation, damageDealtFactor, damageTakenFactor, buffId);
	}

	public boolean isBoneCorpse() {
		return this.death.boneCorpse;
	}

	public boolean isUsableCorpse() {
		return this.death.boneCorpse || this.death.freshCorpse;
	}

	@Override
	public boolean canBeTargetedBy(final CSimulation simulation, final CUnit source,
			final Set<CTargetType> targetsAllowed, final AbilityTargetCheckReceiver<CWidget> receiver) {
		return CUnitVisibility.canBeTargetedBy(this, simulation, source, targetsAllowed, receiver);
	}

	public boolean canBeTargetedBy(final CSimulation simulation, final CUnit source, final boolean targeted,
			final Set<CTargetType> targetsAllowed, final AbilityTargetCheckReceiver<CWidget> receiver) {
		return CUnitVisibility.canBeTargetedBy(this, simulation, source, targeted, targetsAllowed, receiver);
	}

	/**
	 * Measured on 1.29: a script attack order accepts a unit that only its invisibility hides; every other targeting
	 * rule still applies.
	 */
	public boolean canBeTargetedUnseenBy(final CSimulation simulation, final CUnit source,
			final Set<CTargetType> targetsAllowed, final AbilityTargetCheckReceiver<CWidget> receiver) {
		if ((this.visibility.untargetablePlayers & (1 << source.getPlayerIndex())) != 0) {
			receiver.targetCheckFailed(CommandStringErrorKeys.MUST_TARGET_A_UNIT_WITH_THIS_ACTION);
			return false;
		}
		return CUnitVisibility.canBeTargetedBy(this, simulation, source, false, targetsAllowed, receiver,
				simulation.isScriptOrder(), true);
	}

	public boolean canBeTargetedBy(final CSimulation simulation, final CUnit source, final boolean targeted,
			final Set<CTargetType> targetsAllowed, final AbilityTargetCheckReceiver<CWidget> receiver,
			final boolean throughFog) {
		return CUnitVisibility.canBeTargetedBy(this, simulation, source, targeted, targetsAllowed, receiver, throughFog,
				true);
	}

	public boolean canBeAreaTargetedBy(final CSimulation simulation, final CUnit source,
			final CAreaTargetVisibility visibility, final Set<CTargetType> targetsAllowed,
			final AbilityTargetCheckReceiver<CWidget> receiver) {
		return CUnitVisibility.canBeAreaTargetedBy(this, simulation, source, visibility, targetsAllowed, receiver);
	}

	public boolean canBeAreaTargetedBy(final CSimulation simulation, final CUnit source,
			final CAreaTargetVisibility visibility, final Set<CTargetType> targetsAllowed) {
		return canBeAreaTargetedBy(simulation, source, visibility, targetsAllowed,
				IgnoringAbilityTargetCheckReceiver.<CWidget>getInstance());
	}

	/** Held by a net or the like, which has pulled it down. */
	public boolean isSnared() {
		return this.movement.moveDisabled;
	}

	public boolean isMovementDisabled() {
		return (this.moveBehavior == null) || this.movement.moveDisabled;
		// TODO this used to directly return the state of whether our unit was a
		// building. Will it be a problem that I changed it?
		// I was trying to fix attack move on stationary units which was crashing
	}

	/**
	 * Whether the unit is at home on the water: held in place, or with its collision off for a while, a ship or a naga
	 * still swims.
	 */
	public boolean isMovementOnWaterAllowed() {
		return (this.moveBehavior != null) && getOwnMovementType().isPathable((short) ~PathingFlags.UNSWIMABLE);
	}

	/** How the unit moves when nothing holds it and its collision is on. */
	private MovementType getOwnMovementType() {
		return this.scriptMovementOverride != null ? this.scriptMovementOverride : getUnitType().getMovementType();
	}

	public MovementType getMovementType() {
		if (isMovementDisabled()) {
			return MovementType.DISABLED;
		}
		return this.movement.movementOverride != null ? this.movement.movementOverride : getUnitType().getMovementType();
		// later maybe it has unit instance override for windwalk, so this wrapper
		// exists to later mod
	}

	/** What a spell or a walk home with a load switches off again stays on while a script has the pathing off. */
	public void setNoCollisionMovementType(final boolean active) {
		if (active || (this.movement.pathingDisabled && !staysOffTheGround())) {
			this.movement.nextMovementOverride = MovementType.FOOT_NO_COLLISION;
		}
		else {
			this.movement.nextMovementOverride = this.scriptMovementOverride;
		}
	}

	/** The movement type number scripts read: foot 1, fly 2, horse 4, hover 8, float 16, amphibious 32. */
	public int getScriptMovementType() {
		if (this.scriptMovementType != null) {
			return this.scriptMovementType;
		}
		return movementTypeNumber(getUnitType().getMovementType());
	}

	/** Any number can be set and read back; the six movement types also change how the unit moves. */
	public void setScriptMovementType(final int movementTypeNumber) {
		this.scriptMovementType = movementTypeNumber;
		final MovementType movementType = movementTypeOfNumber(movementTypeNumber);
		if (movementType == null) {
			return;
		}
		this.scriptMovementOverride = (movementType == getUnitType().getMovementType()) ? null : movementType;
		if (this.movement.nextMovementOverride != MovementType.FOOT_NO_COLLISION) {
			this.movement.nextMovementOverride = this.scriptMovementOverride;
		}
	}

	private static int movementTypeNumber(final MovementType movementType) {
		switch (movementType) {
		case FLY:
			return 2;
		case HORSE:
			return 4;
		case HOVER:
			return 8;
		case FLOAT:
			return 16;
		case AMPHIBIOUS:
			return 32;
		case DISABLED:
			return 0;
		default:
			return 1;
		}
	}

	private static MovementType movementTypeOfNumber(final int movementTypeNumber) {
		switch (movementTypeNumber) {
		case 1:
			return MovementType.FOOT;
		case 2:
			return MovementType.FLY;
		case 4:
			return MovementType.HORSE;
		case 8:
			return MovementType.HOVER;
		case 16:
			return MovementType.FLOAT;
		case 32:
			return MovementType.AMPHIBIOUS;
		default:
			return null;
		}
	}

	public float getAcquisitionRange() {
		return this.acquisitionRange;
	}

	public void setAcquisitionRange(final float acquisitionRange) {
		this.acquisitionRange = acquisitionRange;
	}

	public void setCurrentHp(final CSimulation game, final float hpValue) {
		setLife(game, Math.min(hpValue, getMaximumLife()));
	}

	/** Gives life back, which brings no dead unit back: a Death Coil may land on one that died on its way. */
	public void heal(final CSimulation game, final float lifeToRegain) {
		if (isDead()) {
			return;
		}
		// Measured: an ethereal unit gains EtherealHealBonus times what heals give it, Heal and Holy Light alike.
		final float bonus = (lifeToRegain > 0) && isUnitType(CUnitTypeJass.ETHEREAL)
				? game.getGameplayConstants().getEtherealHealBonus()
				: 1f;
		float healing = lifeToRegain * bonus * this.healingReceivedFactor;
		if ((this.bonusSources != null) && (healing > 0)) {
			healing *= Math.max(0, 1 + CUnitBonuses.get(this, CUnitBonus.HEALING_RECEIVED_SHARE));
		}
		setLife(game, Math.min(getLife() + healing, getMaximumLife()));
	}

	public void addHealingReceivedFactor(final float factor) {
		this.healingReceivedFactors.add(factor);
		recomputeHealingReceivedFactor();
	}

	public void removeHealingReceivedFactor(final float factor) {
		for (int i = 0; i < this.healingReceivedFactors.size(); i++) {
			if (Float.compare(this.healingReceivedFactors.get(i), factor) == 0) {
				this.healingReceivedFactors.remove(i);
				recomputeHealingReceivedFactor();
				return;
			}
		}
		// Applied before the factors were tracked (older saved game): undo it the way it was applied.
		if (factor != 0f) {
			this.healingReceivedFactor /= factor;
		}
	}

	// Recomputed from the active factors, so a zero factor and add/remove pairs leave no Infinity, NaN or drift.
	private void recomputeHealingReceivedFactor() {
		float product = 1f;
		for (int i = 0; i < this.healingReceivedFactors.size(); i++) {
			product *= this.healingReceivedFactors.get(i);
		}
		this.healingReceivedFactor = product;
	}

	public void restoreMana(final CSimulation game, final float manaToRegain) {
		setMana(Math.min(getMana() + manaToRegain, getMaximumMana()));
	}

	public void resurrect(final CSimulation simulation) {
		CUnitDeath.resurrect(this, simulation);
	}

	/**
	 * Raises a corpse as Animate Dead does. Measured on 1.29: the raised unit uses no food and is left out of
	 * GetPlayerTechCount, GetPlayerUnitCount and GetPlayerTypedUnitCount.
	 */
	public void resurrectAsAnimatedCorpse(final CSimulation simulation) {
		CUnitDeath.resurrect(this, simulation, true);
	}

	public void becomeCorpse(final CSimulation game) {
		CUnitDeath.becomeCorpse(this, game);
	}

	public void becomeCorpse(final CSimulation game, final boolean flesh, final boolean lasting) {
		CUnitDeath.becomeCorpse(this, game, flesh, lasting);
	}

	public void suspendDecay(final CSimulation game, final boolean suspended) {
		CUnitDeath.suspendDecay(this, game, suspended);
	}

	public void endLastingCorpse(final CSimulation game) {
		CUnitDeath.endLastingCorpse(this, game);
	}

	public void holdCorpse(final CSimulation game) {
		CUnitDeath.holdCorpse(this, game);
	}

	public void resetCorpseDecay(final CSimulation game) {
		CUnitDeath.resetCorpseDecay(this, game);
	}

	public void releaseCorpse(final CSimulation game, final float x, final float y) {
		CUnitDeath.releaseCorpse(this, game, x, y);
	}

	public static void releaseStaticReferences() {
		CUnitAcquisition.autoAttackTargetFinderEnum = new AutoAttackTargetFinderEnum();
		CUnitAcquisition.autocastTargetFinderEnum = new AutocastTargetFinderEnum();
		CUnitPlacement.regionCheckerImpl = new RegionCheckerImpl();
		UseAbilityOnTargetByIdVisitor.INSTANCE.reset(null, null, 0, 0);
	}

	boolean canAttackFromHere(final CSimulation game, final CUnit target) {
		return CUnitAcquisition.canAttackFromHere(this, game, target);
	}

	public CBehaviorMove getMoveBehavior() {
		return this.moveBehavior;
	}

	public void setMoveBehavior(final CBehaviorMove moveBehavior) {
		this.moveBehavior = moveBehavior;
	}

	public CBehaviorAttack getAttackBehavior() {
		return this.attackBehavior;
	}

	public void setAttackBehavior(final CBehaviorAttack attackBehavior) {
		this.attackBehavior = attackBehavior;
	}

	public void setAttackMoveBehavior(final CBehaviorAttackMove attackMoveBehavior) {
		this.attackMoveBehavior = attackMoveBehavior;
	}

	public CBehaviorAttackMove getAttackMoveBehavior() {
		return this.attackMoveBehavior;
	}

	public CBehaviorStop getStopBehavior() {
		return this.stopBehavior;
	}

	public void setFollowBehavior(final CBehaviorFollow followBehavior) {
		this.followBehavior = followBehavior;
	}

	public void setPatrolBehavior(final CBehaviorPatrol patrolBehavior) {
		this.patrolBehavior = patrolBehavior;
	}

	public void setHoldPositionBehavior(final CBehaviorHoldPosition holdPositionBehavior) {
		this.holdPositionBehavior = holdPositionBehavior;
	}

	public void setBoardTransportBehavior(final CBehaviorBoardTransport boardTransportBehavior) {
		this.boardTransportBehavior = boardTransportBehavior;
	}

	public CBehaviorFollow getFollowBehavior() {
		return this.followBehavior;
	}

	public CBehaviorPatrol getPatrolBehavior() {
		return this.patrolBehavior;
	}

	public CBehaviorHoldPosition getHoldPositionBehavior() {
		return this.holdPositionBehavior;
	}

	public CBehaviorBoardTransport getBoardTransportBehavior() {
		return this.boardTransportBehavior;
	}

	/** A script of the events of an order ended the unit or took away the ability the order is for. */
	public boolean hasLost(final CAbility ability) {
		return isDead() || isRemovalPending() || !this.abilities.contains(ability);
	}

	public CBehavior pollNextOrderBehavior(final CSimulation game) {
		return CUnitOrders.pollNextOrderBehavior(this, game);
	}

	/**
	 * Measured on 1.29: a script that places a unit with SetUnitPosition ends the order it was on: a walk (move, smart,
	 * attack or patrol to a point), a chase of a unit (follow, attack, a cast on the way), an attack in range and a
	 * hold; SetUnitX and SetUnitY leave it going.
	 */
	/** Set when interruptWalk ended the behavior that is updating, so that its update does not put it back. */
	boolean walkInterrupted;

	public void interruptWalk(final CSimulation game) {
		final CBehavior current = this.orders.currentBehavior;
		if (isDead() || !((current instanceof CBehaviorMove) || (current instanceof CBehaviorPatrol)
				|| (current instanceof CBehaviorAttackMove) || (current instanceof CBehaviorAttack)
				|| (current instanceof CBehaviorHoldPosition))) {
			return;
		}
		order(game, new COrderNoTarget(this.playerIndex, 0, OrderIds.stop, false), false);
		this.orders.lastStartedOrder = null;
		this.walkInterrupted = true;
	}

	public boolean isMoving() {
		return getCurrentBehavior() instanceof CBehaviorMove;
	}

	/** Id of the order started last, 0 when there is none. Only reads. */
	public int getCurrentOrderId() {
		SimThreadGuard.assertSim();
		final COrder order = this.orders.lastStartedOrder;
		return order == null ? 0 : order.getOrderId();
	}

	/**
	 * Whether the unit is held in a work that keeps the orders given to it back or that they would break off: inside a
	 * building it puts up, in a channel, stunned. Only reads.
	 */
	public boolean isHoldingOrdersBack() {
		SimThreadGuard.assertSim();
		final CBehavior current = this.orders.currentBehavior;
		if (!this.orders.acceptingOrders || this.channelOrdersLocked) {
			return true;
		}
		// A behaviour written in a script would have to run the script to answer.
		return (current != null) && !(current instanceof CBehaviorJass)
				&& (current.isChanneling() || !current.interruptable());
	}

	/** Rawcode of the first item of the build or train queue, 0 when the queue is empty. Only reads. */
	public int getQueueFirstTypeId() {
		SimThreadGuard.assertSim();
		if (this.production.buildQueueTypes[0] == null) {
			return 0;
		}
		final War3ID first = this.production.buildQueue[0];
		return first == null ? 0 : first.getValue();
	}

	/**
	 * Copies the next points of the way the unit is walking, nearest first, as x/y pairs into out starting at offset;
	 * returns how many were copied, 0 when it is not walking. Only reads.
	 */
	public int copyPathPoints(final float[] out, final int offset, final int maxPoints) {
		SimThreadGuard.assertSim();
		final CBehavior current = this.orders.currentBehavior;
		return (current instanceof CBehaviorMove) ? ((CBehaviorMove) current).copyPathPoints(out, offset, maxPoints)
				: 0;
	}

	public void setConstructing(final boolean constructing) {
		this.production.constructing = constructing;
		if (constructing) {
			this.production.constructionDamage = 0;
			this.production.progressLeft = 0;
			this.production.endWaitsForWork = false;
			this.unitAnimationListener.playAnimation(true, PrimaryTag.BIRTH, SequenceUtils.EMPTY, 0.0f, true);
		}
	}

	public void setConstructingPaused(final boolean constructingPaused) {
		this.production.constructingPaused = constructingPaused;
	}

	/** The time the running construction or upgrade takes, which the progress bar counts against. */
	public float getConstructionDuration(final CSimulation game) {
		if (this.production.upgradeIdType != null) {
			return game.getUnitData().getUnitType(this.production.upgradeIdType).getBuildTime();
		}
		return this.production.buildTimeOverride > 0 ? this.production.buildTimeOverride
				: this.unitType.getBuildTime();
	}

	public void setBuildTimeOverride(final float buildTimeOverride) {
		this.production.buildTimeOverride = buildTimeOverride;
	}

	public void advanceConstruction(final CSimulation game, final float progress, final float speed) {
		CUnitProduction.advanceConstruction(this, game, progress, speed);
	}

	/** Sets how far the running construction or upgrade is, from 0 to 100, as scripts do. */
	public void setConstructionPercent(final CSimulation game, final int percent) {
		CUnitProduction.setConstructionPercent(this, game, percent);
	}

	public boolean isConstructing() {
		return this.production.constructing && (this.production.upgradeIdType == null);
	}

	public boolean isConstructingPaused() {
		return this.production.constructingPaused;
	}

	public boolean isUpgrading() {
		return this.production.constructing && (this.production.upgradeIdType != null);
	}

	public War3ID getUpgradeIdType() {
		return this.production.upgradeIdType;
	}

	public boolean isConstructingOrUpgrading() {
		return this.production.constructing;
	}

	public float getConstructionProgress() {
		return this.production.constructionProgress;
	}

	/** The players who saw this structure through a reveal made while the map was setting up, a bit each. */
	private transient int seenAtStartPlayers;

	public boolean wasSeenAtStart(final int playerIndex) {
		return (playerIndex >= 0) && ((this.seenAtStartPlayers & (1 << playerIndex)) != 0);
	}

	public void markSeenAtStart(final int playerIndex) {
		this.seenAtStartPlayers |= 1 << playerIndex;
	}

	public void setHidden(final boolean hidden) {
		if (this.hidden && !hidden && (getPathingInstance() != null)) {
			// Measured: a structure keeps blocking sight while hidden, and no longer does once it is shown again.
			getPathingInstance().setOccluderHeight(0);
			getPathingInstance().setOpen(false);
		}
		this.hidden = hidden;
		this.stateNotifier.hideStateChanged();
	}

	/** Measured: a structure a script hides does not stand in the way of units or buildings until it is shown again. */
	public void setHiddenByScript(final boolean hidden) {
		setHidden(hidden);
		if (hidden && (getPathingInstance() != null)) {
			getPathingInstance().setOpen(true);
		}
	}

	public void setPaused(final boolean paused, final CSimulation game) {
		if (paused) {
			this.addStateModBuff(pauseBuff);
		} else {
			this.removeStateModBuff(pauseBuff);
			// Whatever ends the pause ends a script's too: a later hold by a transport or a spell is not the script's.
			this.scriptPaused = false;
			this.scriptPauseCount = 0;
		}
		this.computeUnitState(game, StateModBuffType.PAUSED);
	}

	/**
	 * The same spell cast again while it channels starts over in the behavior it already runs in, so no change of
	 * behavior ends the first cast; what that one holds (a beam, buffs) goes before the new one begins.
	 */
	public void endChannelBeforeRecast(final CSimulation game, final CAbility ability) {
		final CBehavior behavior = this.orders.currentBehavior;
		if ((behavior != null) && (behavior.getCastAbility() == ability) && behavior.isChanneling()) {
			behavior.end(game, true);
		}
	}

	/** The channel of an ability the unit loses ends with it. */
	void endChannelOf(final CSimulation simulation, final CAbility ability) {
		final CBehavior held = getBehaviorBesideStun();
		if ((held != null) && ((held.getCastAbility() == ability)
				|| ((held instanceof ABBehavior) && (((ABBehavior) held).getAbility() == ability)))) {
			interruptChannel(simulation);
		}
	}

	/** What the unit does, or what it goes on with when the stun it is in ends. */
	public CBehavior getBehaviorBesideStun() {
		return (this.orders.interruptedBehavior != null) ? this.orders.interruptedBehavior : this.orders.currentBehavior;
	}

	/**
	 * Measured on 1.29: an item used during a channel ends it before the item takes effect: the end event of the
	 * channel comes before the events of the item.
	 */
	public void endChannelForItem(final CSimulation game, final CAbility itemAbility) {
		final CBehavior behavior = this.orders.currentBehavior;
		if ((itemAbility.getItem() != null) && (behavior != null) && behavior.isChanneling()) {
			interruptChannel(game);
		}
	}

	/** Ends the channel of a spell the unit is held in (measured on 1.29: the cast ends with its end event). */
	public void interruptChannel(final CSimulation game) {
		final CBehavior behavior = getBehaviorBesideStun();
		if (!isDead() && (behavior != null) && behavior.isChanneling()) {
			interruptCast(game);
		}
	}

	/** Ends the cast the unit is in, whether its effect is still to come or it is held in a channel; no order is left. */
	public void interruptCast(final CSimulation game) {
		// the channel's own lock does not hold an end the engine makes; the end of the channel lifts it
		this.channelOrdersLocked = false;
		order(game, new COrderNoTarget(this.playerIndex, 0, OrderIds.stop, false), false);
		releaseChannelOrdersLock(game);
		this.orders.lastStartedOrder = null;
	}

	/**
	 * The unit goes idle at once for a reason of the engine, not of its player (a new owner): a channel's lock does not
	 * refuse it, and the channel ends.
	 */
	void orderIdleByEngine(final CSimulation game) {
		this.channelOrdersLocked = false;
		order(game, (COrder) null, false);
		releaseChannelOrdersLock(game);
	}

	/**
	 * Lifts what a channel that cannot end by its own end leaves on the unit: its refused orders and its disabled
	 * abilities. Nothing to lift when no channel holds them.
	 */
	void releaseChannelOrdersLock(final CSimulation simulation) {
		for (int i = this.abilities.size() - 1; i >= 0; i--) {
			final CAbility ability = (i < this.abilities.size()) ? this.abilities.get(i) : null;
			if ((ability instanceof ChannelAbility) && ((ChannelAbility) ability).getChannelSpell().isLockingOrders()) {
				((ChannelAbility) ability).getChannelSpell().end(simulation, this, ability);
			}
		}
		this.channelOrdersLocked = false;
	}

	public void setChannelOrdersLocked(final boolean locked) {
		this.channelOrdersLocked = locked;
	}

	public boolean isChannelOrdersLocked() {
		return this.channelOrdersLocked;
	}

	/**
	 * A held unit no longer updates its move, so the walk it was in would go on in place. The move plays the walk again
	 * when the unit is let go.
	 */
	public void standIfWalking(final CSimulation game) {
		if (isWalking(game.getGameTurnTick()) && !isDead() && !this.channelOrdersLocked && !isScriptAnimationHeld()) {
			this.unitAnimationListener.playAnimation(false, PrimaryTag.STAND, SequenceUtils.EMPTY, 1.0f, true);
		}
	}

	/** PauseUnit from a script: a pause that stops an unpaused unit also separates it from units it overlaps. */
	public void pauseByScript(final boolean paused, final CSimulation game) {
		final boolean wasPaused = this.paused;
		// 1.29: a pause ends a channel, but one that refuses other orders goes on through it with its time running
		if (paused && !wasPaused && !this.channelOrdersLocked) {
			interruptChannel(game);
		}
		if (paused && !wasPaused) {
			haltStep(game);
			standIfWalking(game);
		}
		this.scriptPaused = paused;
		setPaused(paused, game);
		if (paused && !wasPaused && this.paused) {
			CUnitPlacement.separateFromOverlapping(this, game);
			standFromWork();
		}
	}

	/**
	 * Measured on 1.29: the start of a pause by PauseUnit gives the unit the order of a stun and then undefend; its end was
	 * not measured to give any.
	 */
	public void firePauseOrderEvents(final CSimulation game) {
		if (isDead() || !this.paused) {
			return;
		}
		fireOrderEvents(game, new COrderNoTarget(this.playerIndex, 0, OrderIds.stunned, false));
		if (!isDead() && !isRemovedFromGame()) {
			CUnitStats.orderAbilitiesOff(this, game);
		}
	}

	private void standFromWork() {
		final CBehavior behavior = getCurrentBehavior();
		if ((behavior != null) && behavior.showsWork() && !isDead() && !isScriptAnimationHeld()) {
			this.unitAnimationListener.playAnimation(false, PrimaryTag.STAND, SequenceUtils.EMPTY, 1.0f, true);
		}
	}

	/** BlzPauseUnitEx: pauses add up, and the unit runs again when every one of them was taken back. */
	public void pauseCounted(final boolean paused, final CSimulation game) {
		if (paused) {
			if (this.scriptPauseCount++ == 0) {
				// Only PauseUnit is known to turn orders away.
				final boolean refusesOrders = this.scriptPaused;
				pauseByScript(true, game);
				this.scriptPaused = refusesOrders;
			}
		}
		else if ((this.scriptPauseCount > 0) && (--this.scriptPauseCount == 0)) {
			this.scriptPaused = false;
			setPaused(false, game);
		}
	}

	/**
	 * Measured on 1.29: a unit that a script paused takes no order (move, attack, attack-move) until it is unpaused,
	 * and the order is not kept for later.
	 */
	public boolean isScriptPaused() {
		return this.scriptPaused && this.paused;
	}

	/** Whether PauseUnit or BlzPauseUnitEx holds the unit, and not a transport or a spell. */
	public boolean isPausedByScript() {
		return this.paused && (this.scriptPaused || (this.scriptPauseCount > 0));
	}

	public boolean isHeroGlowAllowed() {
		return this.heroGlowAllowed;
	}

	public void setHeroGlowAllowed(final boolean heroGlowAllowed) {
		this.heroGlowAllowed = heroGlowAllowed;
	}

	/** Whether the glowing team color part of the model draws (BlzShowUnitTeamGlow); only the picture, never a rule. */
	public boolean isTeamGlowShown() {
		return this.teamGlowShown;
	}

	public void setTeamGlowShown(final boolean teamGlowShown) {
		this.teamGlowShown = teamGlowShown;
	}

	public War3ID getScriptSkinId() {
		return this.scriptSkinId;
	}

	public void setScriptSkinId(final War3ID scriptSkinId) {
		this.scriptSkinId = scriptSkinId;
	}

	public boolean isPaused() {
		SimThreadGuard.assertSim();
		return this.paused;
	}

	public void setAcceptingOrders(final boolean acceptingOrders) {
		this.orders.acceptingOrders = acceptingOrders;
	}

	public boolean isHidden() {
		SimThreadGuard.assertSim();
		return this.hidden;
	}

	/**
	 * Measured on 1.29: a unit inside a transport (or burrow, or mine) takes no order from a script; stop is accepted
	 * and does nothing.
	 */
	public boolean isLoaded() {
		return this.loadedIn != null;
	}

	public CUnit getLoadedIn() {
		return this.loadedIn;
	}

	public void setLoadedIn(final CUnit transport) {
		this.loadedIn = transport;
	}

	/**
	 * SetUnitInvulnerable. Measured on 1.29: it adds or removes the Invulnerable ability ('Avul'), so it is one flag
	 * however often it is set, UnitRemoveAbility 'Avul' clears it, and it neither ends nor is ended by spell sources
	 * (Divine Shield, Big Bad Voodoo, a gold mine visit), which are INVULNERABLE state mod buffs of their own.
	 */
	public void setInvulnerable(final CSimulation simulation, final boolean invulnerable) {
		// Saves from before 'Avul' kept the flag in scriptInvulnerable.
		this.invulnerability.scriptInvulnerable = false;
		final CLevelingAbility existing = getAbility(
				GetAbilityByRawcodeVisitor.getInstance().reset(INVULNERABLE_ABILITY_ID));
		if (invulnerable && (existing == null)) {
			final CAbilityType<?> type = simulation.getAbilityData().getAbilityType(INVULNERABLE_ABILITY_ID);
			if (type != null) {
				add(simulation, type.createAbility(simulation.getHandleIdAllocator().createId()));
			}
			else {
				this.invulnerability.scriptInvulnerable = true;
			}
		}
		else if (!invulnerable && (existing != null)) {
			remove(simulation, existing);
		}
		this.invulnerability.invulnerable = this.invulnerability.scriptInvulnerable || this.invulnerability.buffInvulnerable;
	}

	public void setInvulnerableSource(final CSimulation simulation, final StateModBuff source, final boolean active) {
		if (active) {
			addStateModBuff(source);
		}
		else {
			removeStateModBuff(source);
		}
		computeUnitState(simulation, StateModBuffType.INVULNERABLE);
	}

	/**
	 * A worker leaving a gold mine or an Orc building it was inside. Saves from before the per-source state kept that
	 * in the script flag, which leaving cleared.
	 */
	public void endInsideInvulnerable(final CSimulation simulation) {
		this.invulnerability.scriptInvulnerable = false;
		setInvulnerableSource(simulation, INSIDE_INVULNERABLE, false);
	}

	@Override
	public boolean isInvulnerable() {
		return this.invulnerability.invulnerable;
	}

	public boolean isAutoTargetable() {
		return this.auto.autoTargetable;
	}

	public void setWorker(final CUnit unit, final boolean inside) {
		this.production.worker = unit;
		this.production.progressLeft = 0;
		this.production.workerInside = inside;
	}

	public CUnit getWorker() {
		return this.production.worker;
	}

	public void addPowerWorker() {
		this.powerWorkers++;
		this.production.progressLeft = 0;
	}

	public void removePowerWorker() {
		this.powerWorkers--;
		this.production.progressLeft = 0;
	}

	public int getPowerWorkers() {
		return this.powerWorkers;
	}

	public void nudgeAround(final CSimulation simulation, final CUnit structure) {
		CUnitPlacement.nudgeAround(this, simulation, structure);
	}

	/** Teleports this unit to a random fitting spot round the structure. */
	public void placeAroundStructure(final CSimulation simulation, final CUnit structure) {
		CUnitPlacement.placeAroundStructure(this, simulation, structure);
	}

	/** Jumps this unit out from under a structure that has just been started. */
	public void pushOutOfNewStructure(final CSimulation simulation, final CUnit structure) {
		CUnitPlacement.pushOutOfNewStructure(this, simulation, structure);
	}

	public void placeTrainedUnit(final CSimulation simulation, final CUnit trainer, final AbilityTarget rallyPoint) {
		CUnitProduction.placeTrainedUnit(this, simulation, trainer, rallyPoint);
	}

	@Override
	public void setLife(final CSimulation simulation, final float life) {
		applyLife(simulation, life);
		CUnitStats.checkStateEvents(this, false);
	}

	void applyLife(final CSimulation simulation, float life) {
		final boolean wasDead = isDead();
		if ((life > 0) && (life < LIFE_UNDER_WHICH_DEAD)) {
			life = 0;
		}
		super.setLife(simulation, life);
		if (isDead() && !wasDead) {
			CUnitDeath.kill(this, simulation, null);
		}
		else if (wasDead && !isDead()) {
			if (this.placement.collisionRectangle != null) {
				// Put in as a dead one until now (a hero is placed before it gets its life back).
				simulation.getWorldCollision().addUnit(this);
			}
			CUnitAggro.resetFightAfterRevival(this);
			simulation.joinCreepCamps(this);
			if (this.orders.currentBehavior == null) {
				// Its death left it without one.
				this.orders.currentBehavior = this.stopBehavior;
			}
		}
		this.stateNotifier.lifeChanged();
	}

	public War3ID[] getBuildQueue() {
		return this.production.buildQueue;
	}

	public QueueItemType[] getBuildQueueTypes() {
		return this.production.buildQueueTypes;
	}

	public boolean isBuildQueueActive() {
		return this.production.buildQueueTypes[0] != null;
	}

	/**
	 * The unit type queued for training at the given queue slot, else null. Measured on 1.29: every unit in a
	 * training queue, not only the one in progress, counts as an incomplete unit of its player.
	 */
	public War3ID getQueuedTrainingUnitTypeId(final int index) {
		if ((this.production.buildQueueTypes[index] == QueueItemType.UNIT) && !isDead()) {
			return this.production.buildQueue[index];
		}
		return null;
	}

	public float getBuildQueueTimeRemaining(final CSimulation simulation) {
		return CUnitProduction.getBuildQueueTimeRemaining(this, simulation);
	}

	/** The seconds the item at a queue place takes from start to end, for the interface to add up a wait. */
	public float getBuildQueueItemTime(final CSimulation simulation, final int index) {
		return CUnitProduction.buildQueueItemTime(this, simulation, index);
	}

	/** The game turn this unit was last killed on, which its body lying down and a revival leave as it was. */
	public int getKilledTurnTick() {
		return this.death.killedTurnTick;
	}

	/** The game turn this unit last died on, which a revival leaves as it was. */
	public int getDeathTurnTick() {
		return this.death.deathTurnTick;
	}

	public void cancelBuildQueueItem(final CSimulation game, final int cancelIndex) {
		CUnitProduction.cancelBuildQueueItem(this, game, cancelIndex);
	}

	public void cancelBuildQueueItemByOrder(final CSimulation game, final int cancelIndex) {
		CUnitProduction.cancelBuildQueueItemByOrder(this, game, cancelIndex);
	}

	public int getEventOrderId() {
		return this.eventOrderId;
	}

	void setEventOrderId(final int eventOrderId) {
		this.eventOrderId = eventOrderId;
	}

	/** Whether the unit is on the rally order it came out with, which the events of the end of its training do not see. */
	public boolean isOnUnseenRallyOrder() {
		return (this.unseenRallyOrder != null) && (this.unseenRallyOrder == getCurrentOrder());
	}

	void setUnseenRallyOrder(final COrder rallyOrder) {
		this.unseenRallyOrder = rallyOrder;
	}

	int getCastOrderId() {
		return this.castOrderId;
	}

	void setCastOrderId(final int castOrderId) {
		this.castOrderId = castOrderId;
	}

	/** The next order given to the unit reports the order id {@code from} as {@code to}; until {@link #disarmOrderAlias}. */
	public void armOrderAlias(final int from, final int to) {
		this.pendingOrderAliasFrom = from;
		this.pendingOrderAliasTo = to;
	}

	public void disarmOrderAlias() {
		this.pendingOrderAliasFrom = 0;
		this.pendingOrderAliasTo = 0;
	}

	/** A new order replaces the alias of the one before it. */
	void adoptOrderAlias() {
		this.orderAliasFrom = this.pendingOrderAliasFrom;
		this.orderAliasTo = this.pendingOrderAliasTo;
	}

	/** The id a script and the order events see for the unit's order with this id. */
	public int reportedOrderId(final int orderId) {
		return ((this.orderAliasFrom != 0) && (orderId == this.orderAliasFrom)) ? this.orderAliasTo : orderId;
	}

	public void cancelLastBuildQueueItem(final CSimulation game) {
		CUnitProduction.cancelLastBuildQueueItem(this, game);
	}

	public void clearBuildQueueOnDeath(final CSimulation game) {
		CUnitProduction.refundQueue(this, game);
	}

	public void setBuildQueueItem(final CSimulation game, final int index, final War3ID rawcode,
			final QueueItemType queueItemType) {
		CUnitProduction.setBuildQueueItem(this, game, index, rawcode, queueItemType);
	}

	public void queueTrainingUnit(final CSimulation game, final War3ID rawcode) {
		CUnitProduction.queueTrainingUnit(this, game, rawcode);
	}

	public void queueSacrificingUnit(final CSimulation game, final War3ID rawcode, final CUnit sacrifice) {
		CUnitProduction.queueSacrificingUnit(this, game, rawcode, sacrifice);
	}

	public void queueRevivingHero(final CSimulation game, final CUnit hero) {
		CUnitProduction.queueRevivingHero(this, game, hero);
	}

	public void keepFormUntilRevived(final ABTimedTransformationBuff form) {
		this.death.formUntilRevived = form;
	}

	public void setDiedBetweenHeights() {
		this.death.betweenHeights = true;
	}

	/** The type the unit has when it comes back to life: its own, not that of the form it died in. */
	public War3ID getRevivedTypeId() {
		return this.death.formUntilRevived != null ? this.death.formUntilRevived.getTypeAfterForm().getTypeId()
				: getTypeId();
	}

	/** Puts a hero that died in a timed form back in its own, when it comes to life. */
	public void leaveFormOfDeath(final CSimulation game) {
		CUnitProduction.leaveFormOfDeath(this, game);
	}

	public void reviveHeroAt(final CSimulation game, final CUnit reviver, final float lifeFactor,
			final float manaFactor, final float manaStart) {
		CUnitProduction.reviveHeroAt(this, game, reviver, lifeFactor, manaFactor, manaStart);
	}

	public void reviveHeroAtPoint(final CSimulation game, final float x, final float y, final boolean doEyecandy) {
		CUnitProduction.reviveHeroAtPoint(this, game, x, y, doEyecandy);
	}

	public boolean isPathingDisabled() {
		return this.movement.pathingDisabled;
	}

	public void setPathingDisabled(final boolean pathingDisabled) {
		this.movement.pathingDisabled = pathingDisabled;
		setNoCollisionMovementType(false);
	}

	/** A flyer stays in the air and a ship on the water: neither becomes an obstacle for the units on the ground. */
	private boolean staysOffTheGround() {
		final MovementType ownType = getOwnMovementType();
		return (ownType == MovementType.FLY) || (ownType == MovementType.FLOAT);
	}

	/** The spell whose cast or effect event is being handled: its triggers cannot end the cooldown that starts after it. */
	public CAbility getSpellEffectAbility() {
		return this.spellEffectAbility;
	}

	public void setSpellEffectAbility(final CAbility ability) {
		this.spellEffectAbility = ability;
	}

	/** Ends every cooldown except the ones running under the given keys. */
	public void resetCooldownsExcept(final War3ID[] keptKeys) {
		final int[] expire = new int[keptKeys.length];
		final int[] start = new int[keptKeys.length];
		for (int i = 0; i < keptKeys.length; i++) {
			expire[i] = this.rawcodeToCooldownExpireTime.get(keptKeys[i].getValue(), -1);
			start[i] = this.rawcodeToCooldownStartTime.get(keptKeys[i].getValue(), -1);
		}
		final List<CAbilityCooldown> keptOwn = new ArrayList<>(this.ownCooldowns);
		keptOwn.removeIf(own -> !Arrays.asList(keptKeys).contains(own.key));
		resetCooldowns();
		this.ownCooldowns.addAll(keptOwn);
		for (int i = 0; i < keptKeys.length; i++) {
			if (expire[i] != -1) {
				this.rawcodeToCooldownExpireTime.put(keptKeys[i].getValue(), expire[i]);
				this.rawcodeToCooldownStartTime.put(keptKeys[i].getValue(), start[i]);
			}
		}
	}

	public void resetCooldowns() {
		this.rawcodeToCooldownExpireTime.clear();
		this.rawcodeToCooldownStartTime.clear();
		this.ownCooldowns.clear();
		this.cooldownEndTime = 0;
		fireCooldownsChangedEvent();
	}

	public void queueResearch(final CSimulation game, final War3ID rawcode) {
		CUnitProduction.queueResearch(this, game, rawcode);
	}

	public static enum QueueItemType {
		UNIT,
		RESEARCH,
		HERO_REVIVE,
		SACRIFICE;
	}

	public void setRallyPoint(final AbilityTarget target) {
		this.production.rallyPoint = target;
		this.stateNotifier.rallyPointChanged();
	}

	public void internalPublishHeroStatsChanged() {
		this.stateNotifier.heroStatsChanged();
	}

	public AbilityTarget getRallyPoint() {
		return this.production.rallyPoint;
	}

	/** What the units this building makes are sent to, null when they stay. */
	public AbilityTarget getRallyTarget(final CSimulation game) {
		final AbilityTarget rallyPoint = this.production.rallyPoint;
		if ((rallyPoint == this)
				|| ((rallyPoint instanceof final CWidget widget) && (game.getWidget(widget.getHandleId()) != widget))) {
			// It is gone from the game, and its id may be that of another by now.
			return null;
		}
		return rallyPoint;
	}

	/**
	 * Where a unit just made goes: a worker sent to a tree that is felled by now takes the nearest one standing to it.
	 */
	public AbilityTarget getRallyTarget(final CSimulation game, final CUnit made) {
		final AbilityTarget rallyTarget = getRallyTarget(game);
		if ((rallyTarget instanceof final CDestructable felled) && felled.isDead()
				&& felled.getDestType().getTargetedAs().contains(CTargetType.TREE)) {
			final CAbilityHarvest harvest = made.getFirstAbilityOfType(CAbilityHarvest.class);
			if (harvest != null) {
				final CDestructable standing = CBehaviorReturnResources.findNearestTree(made, harvest, game, felled);
				if (standing != null) {
					return standing;
				}
			}
		}
		return rallyTarget;
	}

	@Override
	public <T> T visit(final AbilityTargetVisitor<T> visitor) {
		return visitor.accept(this);
	}

	@Override
	public <T> T visit(final CWidgetVisitor<T> visitor) {
		return visitor.accept(this);
	}

	public int getFoodMade() {
		return this.food.foodMade;
	}

	public int getFoodUsed() {
		return this.food.foodUsed;
	}

	public int setFoodMade(final int foodMade) {
		final int delta = foodMade - this.food.foodMade;
		this.food.foodMade = foodMade;
		return delta;
	}

	public int setFoodUsed(final int foodUsed) {
		final int delta = foodUsed - this.food.foodUsed;
		this.food.foodUsed = foodUsed;
		return delta;
	}

	public void setDefaultBehavior(final CBehavior defaultBehavior) {
		this.orders.defaultBehavior = defaultBehavior;
	}

	public CAbilityGoldMinable getGoldMineData() {
		for (int i = 0, n = this.abilities.size(); i < n; i++) {
			final CAbility ability = this.abilities.get(i);
			if (CAbilityGoldMinable.isGoldMinable(ability)) {
				return (CAbilityGoldMinable) ability;
			}
		}
		return null;
	}

	public CAbilityOverlayedMine getOverlayedGoldMineData() {
		for (int i = 0, n = this.abilities.size(); i < n; i++) {
			final CAbility ability = this.abilities.get(i);
			if (ability instanceof CAbilityOverlayedMine) {
				return (CAbilityOverlayedMine) ability;
			}
		}
		return null;
	}

	public int getGold() {
		for (int i = 0, n = this.abilities.size(); i < n; i++) {
			final CAbility ability = this.abilities.get(i);
			if (CAbilityGoldMinable.isGoldMinable(ability)) {
				return ((CAbilityGoldMinable) ability).getGold();
			}
			if (ability instanceof CAbilityOverlayedMine) {
				return ((CAbilityOverlayedMine) ability).getGold();
			}
		}
		return 0;
	}

	public void setGold(final int goldAmount) {
		for (final CAbility ability : this.abilities) {
			if (CAbilityGoldMinable.isGoldMinable(ability)) {
				((CAbilityGoldMinable) ability).setGold(goldAmount);
			}
			if (ability instanceof CAbilityOverlayedMine) {
				((CAbilityOverlayedMine) ability).setGold(goldAmount);
			}
		}
	}

	public void clearQueuedOrders(final CSimulation game) {
		CUnitOrders.clearQueuedOrders(this, game);
	}

	public Queue<COrder> getOrderQueue() {
		return this.orders.orderQueue;
	}

	/** 1.29: a unit that gave up a chase reads move on its way back; one that lost its target reads 0. */
	public boolean isWalkingToPost() {
		return (this.aggro.guardReturn == GUARD_RETURN_GIVE_UP) && (this.orders.currentBehavior == this.moveBehavior)
				&& (this.moveBehavior != null) && (this.moveBehavior.getRangedBehavior() == null);
	}

	/** 1.29: a creep reads attack on its way to a structure outside its acquisition range and while it hits it. */
	public boolean isGoingForFarStructure() {
		if (!this.aggro.guarding) {
			return false;
		}
		if (this.aggro.structureWalkTarget != null) {
			return true;
		}
		final CBehavior behavior = this.orders.currentBehavior;
		final boolean attacks = (behavior == this.attackBehavior) || ((behavior == this.moveBehavior)
				&& (this.moveBehavior != null) && (this.moveBehavior.getRangedBehavior() == this.attackBehavior));
		if (!attacks || (this.attackBehavior == null) || !(this.attackBehavior.getTarget() instanceof CUnit)) {
			return false;
		}
		final CUnit structure = (CUnit) this.attackBehavior.getTarget();
		final float near = this.acquisitionRange + structure.getUnitType().getCollisionSize();
		return structure.isBuilding() && (structure.distanceSquaredNoCollision(this.aggro.guardX,
				this.aggro.guardY) > (near * near));
	}

	/** Whether this unit was given its order later than the other one, in the same step too. */
	public boolean isOrderedAfter(final CUnit other) {
		return this.orders.orderNumber > other.orders.orderNumber;
	}

	public COrder getCurrentOrder() {
		return this.orders.lastStartedOrder;
	}

	/** The unit has no order any more, while it goes on with what it does. */
	public void forgetCurrentOrder() {
		this.orders.lastStartedOrder = null;
		this.stateNotifier.ordersChanged();
	}

	/**
	 * Measured on 1.29: an animation a script sets on a unit walking under an order is not
	 * replaced by the walk; it repeats while the unit keeps walking, until the unit gets another order or the order
	 * ends. An idle unit plays it once.
	 */
	public void holdScriptAnimation() {
		this.scriptAnimationOrder = this.orders.lastStartedOrder;
	}

	public void releaseScriptAnimation() {
		this.scriptAnimationOrder = null;
	}

	public boolean isScriptAnimationHeld() {
		if ((this.scriptAnimationOrder != null) && (this.scriptAnimationOrder != this.orders.lastStartedOrder)) {
			this.scriptAnimationOrder = null;
		}
		return this.scriptAnimationOrder != null;
	}

	public CAbilityHero getHeroData() {
		for (int i = 0, n = this.abilities.size(); i < n; i++) {
			final CAbility ability = this.abilities.get(i);
			if (ability instanceof CAbilityHero) {
				return (CAbilityHero) ability;
			}
		}
		return null;
	}

	public CAbilityInventory getInventoryData() {
		for (int i = 0, n = this.abilities.size(); i < n; i++) {
			final CAbility ability = this.abilities.get(i);
			if (ability instanceof CAbilityInventory) {
				return (CAbilityInventory) ability;
			}
		}
		return null;
	}

	public CAbilityNeutralBuilding getNeutralBuildingData() {
		for (int i = 0, n = this.abilities.size(); i < n; i++) {
			final CAbility ability = this.abilities.get(i);
			if (ability instanceof CAbilityNeutralBuilding) {
				return (CAbilityNeutralBuilding) ability;
			}
		}
		return null;
	}

	public CAbilityCargoHold getCargoData() {
		for (int i = 0, n = this.abilities.size(); i < n; i++) {
			final CAbility ability = this.abilities.get(i);
			if ((ability instanceof CAbilityCargoHold) && !ability.isSwitchedOff()) {
				return (CAbilityCargoHold) ability;
			}
		}
		return null;
	}

	public void setUnitSpecificAttacks(final List<CUnitAttack> unitSpecificAttacks) {
		this.unitSpecificAttacks = unitSpecificAttacks;
	}

	public void setUnitSpecificCurrentAttacks(final List<CUnitAttack> unitSpecificCurrentAttacks) {
		this.unitSpecificCurrentAttacks = unitSpecificCurrentAttacks;
		computeDerivedFields(NonStackingStatBuffType.ATKSPD);
	}

	public List<CUnitAttack> getUnitSpecificAttacks() {
		return this.unitSpecificAttacks;
	}

	public List<CUnitAttack> getCurrentAttacks() {
		if (this.disableAttacks) {
			return Collections.emptyList();
		}
		if (this.unitSpecificCurrentAttacks != null) {
			return this.unitSpecificCurrentAttacks;
		}
		return Collections.emptyList();
	}

	public void setDisableAttacks(final boolean disableAttacks) {
		this.disableAttacks = disableAttacks;
		this.stateNotifier.attacksChanged();
	}

	public boolean isDisableAttacks() {
		return this.disableAttacks;
	}

	public void onPickUpItem(final CSimulation game, final CItem item, final boolean playUserUISounds) {
		onPickUpItem(game, item, playUserUISounds, null);
	}

	/** absorbingItem is the held item that took in all the charges of the picked up one, or null. */
	public void onPickUpItem(final CSimulation game, final CItem item, final boolean playUserUISounds,
			final CItem absorbingItem) {
		onPickUpItem(game, item, playUserUISounds, absorbingItem, true);
	}

	public void onPickUpItem(final CSimulation game, final CItem item, final boolean playUserUISounds,
			final CItem absorbingItem, final boolean fireEvents) {
		this.stateNotifier.inventoryChanged();
		if (playUserUISounds) {
			game.unitPickUpItemEvent(this, item);
		}
		if (fireEvents) {
			CUnitEvents.firePickUpItemEvents(this, game, item, absorbingItem);
		}
	}

	public void onEquipItem(final CSimulation game, final CItem item) {
		this.stateNotifier.inventoryChanged();
		fireEquipItemEvents(game, item);
	}

	public void onUnequipItem(final CSimulation game, final CItem item) {
		this.stateNotifier.inventoryChanged();
		fireUnequipItemEvents(game, item);
	}

	/** An item the unit holds is in another place of its inventory. */
	public void onItemMoved() {
		this.stateNotifier.inventoryChanged();
	}

	public void onItemChargesChanged() {
		this.stateNotifier.itemChargesChanged();
	}

	public void onDropItem(final CSimulation game, final CItem droppedItem, final boolean playUserUISounds) {
		this.stateNotifier.inventoryChanged();
		if (playUserUISounds) {
			game.unitDropItemEvent(this, droppedItem);
		}
	}

	public boolean isInRegion(final CRegion region, final CRegionManager regionManager) {
		return CUnitPlacement.isInRegion(this, region, regionManager);
	}

	@Override
	public float getMaxLife() {
		return this.stats.maximumLife;
	}

	public boolean isBuilding() {
		SimThreadGuard.assertSim();
		return this.structure;
	}

	public void setStructure(final boolean flag) {
		this.structure = flag;
	}

	/**
	 * Measured on 1.29: an uprooted ancient is still a structure for IsUnitType and is counted by
	 * GetPlayerStructureCount with incomplete structures, though it walks and paths as a unit.
	 */
	public boolean isUprooted() {
		return this.uprooted;
	}

	public void setUprooted(final boolean uprooted) {
		this.uprooted = uprooted;
	}

	public void unlockUpgradedFromTypes(final CSimulation simulation, final CPlayer player) {
		CUnitProduction.unlockUpgradedFromTypes(this, simulation, player);
	}

	public void onRemove(final CSimulation simulation) {
		final boolean wasDead = isDead();
		if ((this.loadedIn != null) && (this.loadedIn.getCargoData() != null)) {
			this.loadedIn.getCargoData().removeUnit(this);
		}
		final CPlayer player = simulation.getPlayer(this.playerIndex);
		player.removeFoodWaiter(this);
		if (this.attackFogMod.getPlayerIndex() != this.playerIndex) {
			simulation.getPlayer(this.attackFogMod.getPlayerIndex()).removeFogModifer(simulation, this.attackFogMod);
			this.attackFogMod.setPlayerIndex(this.playerIndex);
		}
		if (WarsmashConstants.FIRE_DEATH_EVENTS_ON_REMOVEUNIT) {
			// Firing userspace triggers here causes items to appear around the player bases
			// in melee games.
			// (See "Remove creeps and critters from used start locations" implementation)
			setLife(simulation, 0);
		} else {
			if (CUnitProduction.isCounted(this)) {
				CUnitProduction.removeFromTechtree(this, simulation, player);
			} // else techtree was removed upon death
			this.death.falseDeath = false;
			// Whoever builds a structure from the inside does not go with it.
			CUnitUpdate.popoutWorker(this, simulation);
			setHidden(true);
			// setting hidden to let things that refer to this before it gets garbage
			// collected see it as basically worthless
		}
		if (this.moveBehavior != null) {
			this.moveBehavior.withdrawSearch(simulation);
		}
		// Marked before its auras are emptied: they take buffs off this unit one by one and must not put the next one's
		// effect on a unit whose model is already gone.
		this.removedFromGame = true;
		endBehaviorOnRemoval(simulation);
		// Its auras no longer tick; an aura of an ability template ends the buffs it gave by itself (see onUnitRemovedFromGame).
		for (final CAbility ability : new ArrayList<>(this.abilities)) {
			ability.onUnitRemovedFromGame(simulation, this);
			if (!wasDead && (ability instanceof final CAbilityOverlayedMine overlayedMine)) {
				overlayedMine.revealParentMine(simulation);
			}
		}
		killPathingInstance();
		simulation.getWorldCollision().removeUnit(this);
		this.unitAnimationListener = CUnitAnimationListener.NONE;
		// Its listeners (the selection and info panel on the render side) must not keep it, nor it them.
		this.stateListenersUpdates.clear();
		this.stateNotifier = new CUnitStateNotifier();
		// The units it last had around it, gone or going too, each with those it had around it: one kept unit kept them all.
		this.aggro.spellRangeUnits = null;
		UnitGroup.unitRemoved();
		if (wasDead) {
			forgetOthers();
		}
		simulation.freeUnitSlot(this);
	}

	/** What a worker on its way, or held up there by a stun, paid for a building it has not begun comes back. */
	void refundUnbuilt(final CSimulation simulation) {
		for (final CBehavior work : new CBehavior[] { this.orders.currentBehavior, this.orders.interruptedBehavior }) {
			final CBehavior job = work instanceof final CBehaviorMove walk ? walk.getRangedBehavior() : work;
			if (job instanceof final AbstractCBehaviorBuild build) {
				build.refundUnbuilt(simulation);
			}
		}
	}

	/**
	 * What the unit was doing ends when it leaves the game as at its death: what a channel holds on others (a beam,
	 * buffs, units paused for a teleport), a wisp's tree or a builder's place must not stay for ever.
	 */
	private void endBehaviorOnRemoval(final CSimulation simulation) {
		final CBehavior behavior = this.orders.currentBehavior;
		final CBehavior interrupted = this.orders.interruptedBehavior;
		if ((behavior != null) && behavior.endsOnRemoval()) {
			this.orders.currentBehavior = this.stopBehavior;
			behavior.end(simulation, true);
		}
		// What a stun or sleep only held up.
		if ((interrupted != null) && (interrupted != behavior) && interrupted.endsOnRemoval()) {
			this.orders.interruptedBehavior = null;
			interrupted.end(simulation, true);
		}
		// The end of a channel may have shown its caster again.
		setHidden(true);
	}

	/**
	 * A living unit keeps the last target it had. If that one, long removed, kept its own last target and so on, all
	 * units that ever fought would stay in memory. A unit removed alive may have a hit or an effect still to come, which
	 * asks for its target.
	 */
	private void forgetOthers() {
		if (this.moveBehavior != null) {
			this.moveBehavior.forgetTargets();
		}
		if (this.attackBehavior != null) {
			this.attackBehavior.forgetTarget();
		}
		if (this.followBehavior != null) {
			this.followBehavior.forgetTarget();
		}
		if (this.boardTransportBehavior != null) {
			this.boardTransportBehavior.forgetTarget();
		}
		this.acquisition.farUnit = null;
		this.aggro.forgetSources();
	}

	/**
	 * After the step that removed it, a unit's handle no longer refers to anything: as measured in the original game,
	 * scripts then read type 0, position 0, no owner and not hidden.
	 */
	public boolean isRemovedFromGame() {
		return this.removedFromGame;
	}

	public boolean isRemovalPending() {
		return this.removalPending;
	}

	void setRemovalPending(final boolean removalPending) {
		this.removalPending = removalPending;
	}

	@Override
	public boolean isGoneFromGame() {
		return this.removedFromGame;
	}

	static enum StateListenerUpdateType {
		ADD,
		REMOVE;
	}

	static final class StateListenerUpdate {
		final CUnitStateListener listener;
		private final StateListenerUpdateType updateType;

		public StateListenerUpdate(final CUnitStateListener listener, final StateListenerUpdateType updateType) {
			this.listener = listener;
			this.updateType = updateType;
		}

		public StateListenerUpdateType getUpdateType() {
			return this.updateType;
		}
	}

	public void cancelConstruction(final CSimulation game) {
		CUnitProduction.cancelConstruction(this, game);
	}

	public void cancelUpgrade(final CSimulation game) {
		CUnitProduction.cancelUpgrade(this, game);
	}

	public void beginUpgrade(final CSimulation game, final War3ID rawcode) {
		CUnitProduction.beginUpgrade(this, game, rawcode);
	}

	public void setUnitState(final CSimulation game, final CUnitState whichUnitState, final float value) {
		CUnitStats.setUnitState(this, game, whichUnitState, value);
	}

	public RemovableTriggerEvent addStateEvent(final GlobalScope globalScope, final Trigger whichTrigger,
			final CUnitState state, final CLimitOp limitOp, final double limitValue) {
		return CUnitStats.addStateEvent(this, globalScope, whichTrigger, state, limitOp, limitValue);
	}

	public float getUnitState(final CSimulation game, final CUnitState whichUnitState) {
		return CUnitStats.getUnitState(this, game, whichUnitState);
	}

	/** A unit state as a script reads it, at the exact time of the timer now firing. */
	/**
	 * Measured on 1.29: a unit dead before the game starts (killed or made a corpse in the map's main or by a 0 s timer)
	 * reads, from the game's first moments, as much life as it would regenerate in a ten-thousandth of a second (a
	 * Footman 0.000025, a Ghoul off the blight 0), so IsUnitDeadBJ no longer holds for it and
	 * CreatePermanentCorpseLocBJ does not keep its corpse; a unit that dies later reads 0.
	 */
	static final float START_DEAD_LIFE_PER_REGEN = 0.0001f;
	private static final int START_TURNS = 1;

	/**
	 * Measured on 1.29: a script can write the life of a dead unit and read the value back, but the unit stays dead
	 * and the value takes no part in the game. What it writes to a unit dead before the game starts holds only until
	 * the game sets that unit's life.
	 */
	public void setDeadScriptLife(final CSimulation game, final float value) {
		this.deadScriptLife = Math.min(value, getMaximumLife());
		this.deadScriptLifeTurnTick = game.getGameTurnTick();
	}

	public float getScriptLife(final CSimulation game) {
		if (isDead()) {
			final boolean deadAtStart = this.death.diedTurnTick <= START_TURNS;
			final boolean started = game.getGameTurnTick() > START_TURNS;
			if (!Float.isNaN(this.deadScriptLife)
					&& (!deadAtStart || !started || (this.deadScriptLifeTurnTick > START_TURNS))) {
				return this.deadScriptLife;
			}
			if (deadAtStart && started) {
				return Math.max(0, CUnitStats.lifeRegenPerSecond(this, game)) * START_DEAD_LIFE_PER_REGEN;
			}
			return 0;
		}
		return getLife();
	}

	public float getScriptUnitState(final CSimulation game, final CUnitState whichUnitState) {
		return CUnitStats.getScriptUnitState(this, game, whichUnitState);
	}

	public boolean isUnitType(final CUnitTypeJass whichUnitType) {
		return CUnitTypes.isUnitType(this, whichUnitType);
	}

	public void addCheesyStateModBuff(final CSimulation game, final StateModBuffType type) {
		CUnitTypes.addCheesyStateModBuff(this, game, type);
	}

	public boolean removeCheesyStateModBuff(final CSimulation game, final StateModBuffType type) {
		return CUnitTypes.removeCheesyStateModBuff(this, game, type);
	}

	public boolean addUnitType(final CSimulation game, final CUnitTypeJass whichUnitType) {
		return CUnitTypes.addUnitType(this, game, whichUnitType);
	}

	public boolean removeUnitType(final CSimulation game, final CUnitTypeJass whichUnitType) {
		return CUnitTypes.removeUnitType(this, game, whichUnitType);
	}

	public Set<CUnitAppliedUpgrade> getAppliedUpgrades() {
		return this.appliedUpgrades;
	}

	public int getLevelOfAppliedUpgrade(War3ID id) {
		CUnitAppliedUpgrade upgrade = CUnitTypes.getAppliedUpgrade(this, id);
		if (upgrade != null) {
			return upgrade.getLevel();
		}
		return 0;
	}

	public void applyUpgrade(CSimulation simulation, CUpgradeType upgradeType, int level) {
		CUnitTypes.applyUpgrade(this, simulation, upgradeType, level);
	}

	public void unapplyUpgrade(CSimulation simulation, CUpgradeType upgradeType) {
		CUnitTypes.unapplyUpgrade(this, simulation, upgradeType);
	}

	public void unapplyUpgrade(CSimulation simulation, CUpgradeType upgradeType, CUnitAppliedUpgrade upgrade) {
		CUnitTypes.unapplyUpgrade(this, simulation, upgradeType, upgrade);
	}

	public int getTriggerEditorCustomValue() {
		return this.triggerEditorCustomValue;
	}

	public void setTriggerEditorCustomValue(final int triggerEditorCustomValue) {
		this.triggerEditorCustomValue = triggerEditorCustomValue;
	}

	/** The unit's name: its type's, unless a trigger renamed this unit (BlzSetUnitName). */
	public String getName() {
		return this.nameOverride == null ? this.unitType.getName() : this.nameOverride;
	}

	public void setName(final String name) {
		this.nameOverride = name;
	}

	public static String maybeMeaningfulName(final CUnit unit) {
		if (unit == null) {
			return "null";
		}
		return unit.getUnitType().getName();
	}

	public void fireCooldownsChangedEvent() {
		this.stateNotifier.ordersChanged();
	}

	/**
	 * The ability a script names by rawcode. Besides the leveling abilities this finds the engine's own ones
	 * (attack, move, build, train queue, upgrade, hero, shops), which the original also lets scripts read, remove and
	 * make permanent.
	 */
	public CAbility getAbilityByRawcode(final War3ID rawcode) {
		final CLevelingAbility leveling = getAbility(GetAbilityByRawcodeVisitor.getInstance().reset(rawcode));
		if (leveling != null) {
			return leveling;
		}
		for (int i = 0, n = this.abilities.size(); i < n; i++) {
			final CAbility ability = this.abilities.get(i);
			// Measured: the original has no 'Arev' on an altar (reviving is part of its train queue, 'Aque').
			if (!(ability instanceof CLevelingAbility) && !(ability instanceof CAbilityReviveHero)
					&& rawcode.equals(ability.getAlias())) {
				return ability;
			}
		}
		return null;
	}

	public void releaseBehaviors(final CSimulation game, final CBehavior... released) {
		CUnitOrders.releaseBehaviors(this, game, released);
	}

	public int getAbilityLevel(final War3ID abilityId) {
		final CLevelingAbility ability = getAbility(GetAbilityByRawcodeVisitor.getInstance().reset(abilityId));
		if (ability == null) {
			return 0;
		} else {
			return ability.getLevel();
		}
	}

	public boolean chargeMana(final int manaCost) {
		if (this.stats.mana >= manaCost) {
			setMana(this.stats.mana - manaCost);
			return true;
		}
		return false;
	}

	public void fireSpellEvents(final CSimulation game, final JassGameEventsWar3 eventId, final CAbility ability,
			AbilityTarget target) {
		CUnitEvents.fireSpellEvents(this, game, eventId, ability, target);
	}

	public void fireSpellEventsNoTarget(final CSimulation game, final JassGameEventsWar3 eventId,
			final CAbility ability) {
		CUnitEvents.fireSpellEventsNoTarget(this, game, eventId, ability);
	}

	public void fireSpellEventsPointTarget(final CSimulation game, final JassGameEventsWar3 eventId,
			final CAbility ability, final AbilityPointTarget target) {
		CUnitEvents.fireSpellEventsPointTarget(this, game, eventId, ability, target);
	}

	public void fireSpellEventsUnitTarget(final CSimulation game, final JassGameEventsWar3 eventId,
			final CAbility ability, final CUnit target) {
		CUnitEvents.fireSpellEventsUnitTarget(this, game, eventId, ability, target);
	}

	public void fireSpellEventsItemTarget(final CSimulation game, final JassGameEventsWar3 eventId,
			final CAbility ability, final CItem target) {
		CUnitEvents.fireSpellEventsItemTarget(this, game, eventId, ability, target);
	}

	public void fireSpellEventsDestructableTarget(final CSimulation game, final JassGameEventsWar3 eventId,
			final CAbility ability, final CDestructable target) {
		CUnitEvents.fireSpellEventsDestructableTarget(this, game, eventId, ability, target);
	}

	public void fireSelectionEvents(final CSimulation game, final CPlayer selector, final boolean selected) {
		CUnitEvents.fireSelectionEvents(this, game, selector, selected);
	}

	public void firePickUpItemEvents(final CSimulation game, final CItem item) {
		CUnitEvents.firePickUpItemEvents(this, game, item);
	}

	public void fireStackItemEvents(final CSimulation game, final CItem source, final CItem target,
			final int targetPreviousCharges) {
		CUnitEvents.fireStackItemEvents(this, game, source, target, targetPreviousCharges);
	}

	public void fireUseItemEvents(final CSimulation game, final CItem item) {
		CUnitEvents.fireUseItemEvents(this, game, item);
	}

	public void fireDropItemEvents(final CSimulation game, final CItem item) {
		CUnitEvents.fireDropItemEvents(this, game, item);
	}

	public void fireEquipItemEvents(final CSimulation game, final CItem item) {
		CUnitEvents.fireItemEvents(this, game, item, JassGameEventsWar3.EVENT_UNIT_EQUIP_ITEM,
				JassGameEventsWar3.EVENT_PLAYER_UNIT_EQUIP_ITEM);
	}

	public void fireUnequipItemEvents(final CSimulation game, final CItem item) {
		CUnitEvents.fireItemEvents(this, game, item, JassGameEventsWar3.EVENT_UNIT_UNEQUIP_ITEM,
				JassGameEventsWar3.EVENT_PLAYER_UNIT_UNEQUIP_ITEM);
	}

	void fireItemEvents(final CSimulation game, final CItem item, final JassGameEventsWar3 unitEvent,
			final JassGameEventsWar3 playerEvent) {
		CUnitEvents.fireItemEvents(this, game, item, unitEvent, playerEvent);
	}

	/** Measured: a new unit whose autocast is on from the start tells of the order that turns it on. */
	void fireOrderEventsOfFirstAutocast(final CSimulation game) {
		if (this.autocastAbility instanceof GenericSingleIconActiveAbility) {
			final GenericSingleIconActiveAbility ability = (GenericSingleIconActiveAbility) this.autocastAbility;
			if (ability.getAutoCastOnOrderId() != 0) {
				fireOrderEvents(game, new COrderNoTarget(this.playerIndex, ability.getHandleId(),
						ability.getAutoCastOnOrderId(), false));
			}
		}
	}

	public void fireOrderEvents(final CSimulation game, final COrderNoTarget order) {
		CUnitEvents.fireOrderEvents(this, game, order);
	}

	public void fireOrderEvents(final CSimulation game, final COrderTargetPoint order) {
		CUnitEvents.fireOrderEvents(this, game, order);
	}

	public void fireOrderEvents(final CSimulation game, final COrderTargetWidget order) {
		CUnitEvents.fireOrderEvents(this, game, order);
	}

	public void fireConstructFinishEvents(final CSimulation game) {
		CUnitEvents.fireConstructFinishEvents(this, game);
	}

	public void fireSummonEvents(final CSimulation game) {
		CUnitEvents.fireSummonEvents(this, game);
	}

	public void fireHeroLevelEvents(final CSimulation game) {
		CUnitEvents.fireHeroLevelEvents(this, game);
	}

	public void fireHeroSkillEvents(final CSimulation game, final War3ID skill, final int skillLevel) {
		CUnitEvents.fireHeroSkillEvents(this, game, skill, skillLevel);
	}

	public void fireLoadedEvents(final CSimulation game, final CUnit transport) {
		CUnitEvents.fireLoadedEvents(this, game, transport);
	}

	public void fireHeroRevivableEvents(final CSimulation game) {
		CUnitEvents.fireHeroRevivableEvents(this, game);
	}

	public void fireHeroReviveEvents(final CSimulation game, final JassGameEventsWar3 unitEventType,
			final JassGameEventsWar3 playerEventType) {
		CUnitEvents.fireHeroReviveEvents(this, game, unitEventType, playerEventType);
	}

	public void fireTrainFinishEvents(final CSimulation game, final CUnit trainedUnit) {
		CUnitEvents.fireTrainFinishEvents(this, game, trainedUnit);
	}

	public void fireResearchFinishEvents(final CSimulation game, final War3ID researched) {
		CUnitEvents.fireResearchFinishEvents(this, game, researched);
	}

	public boolean isHero() {
		CAbility hdata = getHeroData();
		return hdata != null && !hdata.isDisabled(); // in future maybe do this with better performance
	}

	public boolean isUnitAlly(final CPlayer whichPlayer) {
		return whichPlayer.hasAlliance(getPlayerIndex(), CAllianceType.PASSIVE);
	}

	public ResourceType backToWork(final CSimulation game, final ResourceType defaultResourceType) {
		// if possible, check if this is a worker and send it to work
		for (final CAbility ability : this.abilities) {
			if (ability instanceof CAbilityHarvest) {
				final CAbilityHarvest abilityHarvest = (CAbilityHarvest) ability;
				final int carriedResourceAmount = abilityHarvest.getCarriedResourceAmount();
				final ResourceType carriedResourceType = abilityHarvest.getCarriedResourceType();
				if (carriedResourceAmount != 0) {
					switch (carriedResourceType) {
					case GOLD:
						if (carriedResourceAmount >= abilityHarvest.getGoldCapacity()) {
							abilityHarvest.getBehaviorReturnResources().reset(game);
							this.order(game, OrderIds.returnresources,
									abilityHarvest.getBehaviorReturnResources().findNearestDropoffPoint(game));
						} else {
							this.order(game, OrderIds.harvest, CBehaviorReturnResources.findNearestMine(this, game));
						}
						return ResourceType.GOLD;
					case LUMBER:
						if (carriedResourceAmount >= abilityHarvest.getLumberCapacity()) {
							abilityHarvest.getBehaviorReturnResources().reset(game);
							this.order(game, OrderIds.returnresources,
									abilityHarvest.getBehaviorReturnResources().findNearestDropoffPoint(game));
						} else {
							this.order(game, OrderIds.harvest, findTreeToWorkAt(game, abilityHarvest));
						}
						return ResourceType.LUMBER;
					default:
						throw new IllegalStateException(
								"Worker was carrying a resource of unsupported type: " + carriedResourceType);
					}
				} else if (carriedResourceType != null) {
					if (carriedResourceType == ResourceType.GOLD) {
						this.order(game, OrderIds.harvest, CBehaviorReturnResources.findNearestMine(this, game));
						return ResourceType.GOLD;
					} else if (carriedResourceType == ResourceType.LUMBER) {
						this.order(game, OrderIds.harvest, findTreeToWorkAt(game, abilityHarvest));
						return ResourceType.LUMBER;
					}
				} else if (defaultResourceType != null) {
					if (((defaultResourceType == ResourceType.GOLD) || (abilityHarvest.getLumberCapacity() == 0))
							&& (abilityHarvest.getGoldCapacity() > 0)) {
						this.order(game, OrderIds.harvest, CBehaviorReturnResources.findNearestMine(this, game));
						return ResourceType.GOLD;
					} else if (abilityHarvest.getLumberCapacity() > 0) {
						this.order(game, OrderIds.harvest, findTreeToWorkAt(game, abilityHarvest));
						return ResourceType.LUMBER;
					}
				}
			}
		}

		return null;
	}

	/** The tree nearest to the last one it cut, or to itself if it never did. */
	private CDestructable findTreeToWorkAt(final CSimulation game, final CAbilityHarvest harvest) {
		final CWidget last = harvest.getLastHarvestTarget();
		return CBehaviorReturnResources.findNearestTree(this, harvest, game, last == null ? this : last);
	}

	public void notifyAttacksChanged() {
		this.stateNotifier.attacksChanged();
	}

	public void notifyOrdersChanged() {
		this.stateNotifier.ordersChanged();
	}

	public void notifyAbilitiesChanged() {
		this.stateNotifier.abilitiesChanged();
	}

	public void notifyUpgradesChanged() {
		this.stateNotifier.upgradesChanged();
	}

	public void setConstructionConsumesWorker(final boolean constructionConsumesWorker) {
		this.production.constructionConsumesWorker = constructionConsumesWorker;
	}

	public boolean isConstructionConsumesWorker() {
		return this.production.constructionConsumesWorker;
	}

	public CDefenseType getDefenseType() {
		return this.defenseState.defenseType;
	}

	public void setDefenseType(final CDefenseType defenseType) {
		this.defenseState.defenseType = defenseType;
		this.defenseState.defenseTypeIndex = defenseType.ordinal();
	}

	/**
	 * The armor type as the damage table index it is looked up by; upgrades can push it past the last type, where the
	 * game reads on into the table (see {@link CGameplayConstants#getDamageRatioAgainst(CAttackType, int)}).
	 */
	public int getDefenseTypeIndex() {
		final int index = this.defenseState.defenseTypeIndex;
		// A unit type change sets the type alone (its upgrades are taken off before and put back after).
		return (defenseTypeOfIndex(index) == this.defenseState.defenseType) ? index
				: this.defenseState.defenseType.ordinal();
	}

	public void setDefenseTypeIndex(final int defenseTypeIndex) {
		this.defenseState.defenseTypeIndex = defenseTypeIndex;
		this.defenseState.defenseType = defenseTypeOfIndex(defenseTypeIndex);
	}

	private static CDefenseType defenseTypeOfIndex(final int defenseTypeIndex) {
		return CDefenseType.VALUES[Math.max(0, Math.min(CDefenseType.VALUES.length - 1, defenseTypeIndex))];
	}

	public float getCurrentSightRadius(final CSimulation game) {
		return CUnitVisibility.getCurrentSightRadius(this, game);
	}

	/** Changes what is added to the unit's sight radius by day and by night; the radius glides to it. */
	public void addSightBonus(final CSimulation game, final float bonus) {
		final float before = CUnitVisibility.getSightTarget(this, game);
		this.visibility.sightBonus += bonus;
		glideSightFrom(game, before);
	}

	/** For a change made where there is no game at hand: the radius has it at once. */
	public void addSightBonus(final float bonus) {
		this.visibility.sightBonus += bonus;
	}

	public void addUltravision(final CSimulation game) {
		final float before = CUnitVisibility.getSightTarget(this, game);
		this.visibility.ultravisionSources++;
		glideSightFrom(game, before);
	}

	public void removeUltravision(final CSimulation game) {
		if (this.visibility.ultravisionSources > 0) {
			final float before = CUnitVisibility.getSightTarget(this, game);
			this.visibility.ultravisionSources--;
			glideSightFrom(game, before);
		}
	}

	void glideSightFrom(final CSimulation game, final float targetBefore) {
		CUnitVisibility.glideSight(this, game, CUnitVisibility.getSightTarget(this, game) - targetBefore);
	}

	/** To be called once the unit is made: from now on its sight radius glides to what changes make of it. */
	public void startSightGlides() {
		this.visibility.sightGlidesOn = true;
	}

	public EnumSet<CTargetType> getTargetedAs() {
		return this.targetedAs;
	}

	public void updateFogOfWar(final CSimulation game) {
		CUnitVisibility.updateFogOfWar(this, game, game.getPlayer(this.playerIndex).getFogOfWar());
	}

	public void updateFogOfWar(final CSimulation game, final CPlayerFogOfWar fogOfWar) {
		CUnitVisibility.updateFogOfWar(this, game, fogOfWar);
	}

	/** How far the unit, dead now, still shows what is around it. */
	public float getDyingSightRadius(final CSimulation game) {
		return CUnitVisibility.getDyingSightRadius(this, game);
	}

	void initSightCap(final CSimulation game) {
		CUnitVisibility.initSightCap(this, game);
	}

	/** The sight radius with the limit of a unit no human sees with. */
	public float getOwnSightRadius(final CSimulation game) {
		return CUnitVisibility.getOwnSightRadius(this, game);
	}

	public void setExplodesOnDeath(final boolean explodesOnDeath) {
		this.death.explodesOnDeath = explodesOnDeath;
		if (!explodesOnDeath) {
			// Not for a buff that is on it either.
			this.death.explodingBuffs = 0;
			this.death.explodingBuffId = null;
		}
	}

	public void setExplodesOnDeathBuffId(final War3ID explodesOnDeathBuffId) {
		this.death.explodesOnDeathBuffId = explodesOnDeathBuffId;
	}

	public void addExplodingBuff(final War3ID buffId) {
		this.death.explodingBuffs++;
		this.death.explodingBuffId = buffId;
	}

	public void removeExplodingBuff() {
		if (this.death.explodingBuffs > 0) {
			this.death.explodingBuffs--;
			if (this.death.explodingBuffs == 0) {
				this.death.explodingBuffId = null;
			}
		}
		else {
			// A buff of a game saved before they were counted.
			this.death.explodesOnDeath = false;
			this.death.explodesOnDeathBuffId = null;
		}
	}

	public boolean isExplodesOnDeath() {
		return this.death.isExploding();
	}

	public List<CUnitAttackPreDamageListener> getPreDamageListenersForPriority(
			final CUnitAttackPreDamageListenerPriority priority) {
		return this.preDamageListeners.get(priority);
	}

	public void addPreDamageListener(final CUnitAttackPreDamageListenerPriority priority,
			final CUnitAttackPreDamageListener listener) {
		List<CUnitAttackPreDamageListener> list = this.preDamageListeners.get(priority);
		if (list == null) {
			list = new ArrayList<>();
		}
		list.add(0, listener);
	}

	public void removePreDamageListener(final CUnitAttackPreDamageListenerPriority priority,
			final CUnitAttackPreDamageListener listener) {
		final List<CUnitAttackPreDamageListener> list = this.preDamageListeners.get(priority);
		if (list != null) {
			list.remove(listener);
		}
	}

	public void addBehaviorChangeListener(final CUnitBehaviorChangeListener listener) {
		this.behaviorChangeListeners.add(0, listener);
	}

	public void removeBehaviorChangeListener(final CUnitBehaviorChangeListener listener) {
		this.behaviorChangeListeners.remove(listener);
	}

	public void addDamageTakenModificationListener(final CUnitAttackDamageTakenModificationListener listener) {
		this.damageTakenModificationListeners.add(0, listener);
	}

	public void removeDamageTakenModificationListener(final CUnitAttackDamageTakenModificationListener listener) {
		this.damageTakenModificationListeners.remove(listener);
	}

	public void addFinalDamageTakenModificationListener(
			final CUnitAttackFinalDamageTakenModificationListener listener) {
		this.finalDamageTakenModificationListeners.add(0, listener);
	}

	public void removeFinalDamageTakenModificationListener(
			final CUnitAttackFinalDamageTakenModificationListener listener) {
		this.finalDamageTakenModificationListeners.remove(listener);
	}

	public void addDamageTakenListener(final CUnitAttackDamageTakenListener listener) {
		this.damageTakenListeners.add(0, listener);
	}

	public void removeDamageTakenListener(final CUnitAttackDamageTakenListener listener) {
		this.damageTakenListeners.remove(listener);
	}

	public void addDeathReplacementEffect(final CUnitDeathReplacementEffectPriority priority,
			final CUnitDeathReplacementEffect listener) {
		List<CUnitDeathReplacementEffect> list = this.deathReplacementEffects.get(priority);
		if (list == null) {
			list = new ArrayList<>();
		}
		list.add(0, listener);
	}

	public void removeDeathReplacementEffect(final CUnitDeathReplacementEffectPriority priority,
			final CUnitDeathReplacementEffect listener) {
		final List<CUnitDeathReplacementEffect> list = this.deathReplacementEffects.get(priority);
		if (list != null) {
			list.remove(listener);
		}
	}

	public void addEvasionListener(final CUnitAttackEvasionListener listener) {
		this.evasionListeners.add(0, listener);
	}

	public void removeEvasionListener(final CUnitAttackEvasionListener listener) {
		this.evasionListeners.remove(listener);
	}

	public void addAttackProjReactionListener(final CUnitAttackProjReactionListener listener) {
		this.attackProjReactionListeners.add(0, listener);
	}

	public void removeAttackProjReactionListener(final CUnitAttackProjReactionListener listener) {
		this.attackProjReactionListeners.remove(listener);
	}

	public void addAbilityProjReactionListener(final CUnitAbilityProjReactionListener listener) {
		this.abilityProjReactionListeners.add(0, listener);
	}

	public void removeAbilityProjReactionListener(final CUnitAbilityProjReactionListener listener) {
		this.abilityProjReactionListeners.remove(listener);
	}

	public void addAbilityEffectReactionListener(final CUnitAbilityEffectReactionListener listener) {
		this.abilityEffectReactionListeners.add(0, listener);
	}

	public void removeAbilityEffectReactionListener(final CUnitAbilityEffectReactionListener listener) {
		this.abilityEffectReactionListeners.remove(listener);
	}

	public List<CUnitAttackPostDamageListener> getPostDamageListeners() {
		return this.postDamageListeners;
	}

	public void addPostDamageListener(final CUnitAttackPostDamageListener listener) {
		this.postDamageListeners.add(0, listener);
	}

	public void removePostDamageListener(final CUnitAttackPostDamageListener listener) {
		this.postDamageListeners.remove(listener);
	}

	public void addAttackModifier(final CUnitAttackModifier modifier) {
		this.attackModifiers.add(0, modifier);
	}

	public void removeAttackModifier(final CUnitAttackModifier modifier) {
		this.attackModifiers.remove(modifier);
	}

	public void addBonusSource(final CUnitBonusSource source) {
		if (this.bonusSources == null) {
			this.bonusSources = new ArrayList<>(2);
		}
		this.bonusSources.add(source);
	}

	public boolean hasEventCasts() {
		return this.eventCasts != null;
	}

	public List<CAbilityCastOnEvent> getEventCasts() {
		return this.eventCasts == null ? Collections.emptyList() : this.eventCasts;
	}

	public void addEventCast(final CAbilityCastOnEvent ability) {
		if (this.eventCasts == null) {
			this.eventCasts = new ArrayList<>(2);
		}
		this.eventCasts.add(ability);
	}

	public void removeEventCast(final CAbilityCastOnEvent ability) {
		if (this.eventCasts != null) {
			this.eventCasts.remove(ability);
			if (this.eventCasts.isEmpty()) {
				this.eventCasts = null;
			}
		}
	}

	public void removeBonusSource(final CUnitBonusSource source) {
		if (this.bonusSources != null) {
			this.bonusSources.remove(source);
			if (this.bonusSources.isEmpty()) {
				this.bonusSources = null;
			}
		}
	}

	public void beginCooldown(final CSimulation game, final War3ID abilityId, final float cooldownDuration) {
		if (abilityId == null) {
			return;
		}
		final int gameTurnTick = game.getGameTurnTick();
		final boolean noCooldowns = game.getPlayer(this.playerIndex).hasCheat(CReleaseCheats.NO_COOLDOWNS);
		this.rawcodeToCooldownExpireTime.put(abilityId.getValue(),
				gameTurnTick + (noCooldowns ? 0 : CTimer.ceilSteps(cooldownDuration)));
		this.rawcodeToCooldownStartTime.put(abilityId.getValue(), gameTurnTick);
		for (int i = this.ownCooldowns.size() - 1; i >= 0; i--) {
			if (abilityId.equals(this.ownCooldowns.get(i).key)) {
				this.ownCooldowns.remove(i);
			}
		}
		fireCooldownsChangedEvent();
	}

	/**
	 * Starts (or with no length ends) the cooldown of this one ability; the others that share its key keep theirs. The
	 * next cooldown started under the key counts for all of them again.
	 */
	public void beginOwnCooldown(final CSimulation game, final CAbility ability, final War3ID key,
			final float cooldownDuration) {
		final int gameTurnTick = game.getGameTurnTick();
		final boolean noCooldowns = game.getPlayer(this.playerIndex).hasCheat(CReleaseCheats.NO_COOLDOWNS);
		forgetOwnCooldown(ability);
		this.ownCooldowns.add(new CAbilityCooldown(ability, key, gameTurnTick,
				gameTurnTick + (noCooldowns ? 0 : CTimer.ceilSteps(cooldownDuration))));
		fireCooldownsChangedEvent();
	}

	/** Takes seconds off the cooldown that runs under the key, if one does. */
	public void shortenCooldown(final CSimulation game, final War3ID key, final float seconds) {
		final int remaining = getCooldownRemainingTicks(game, key);
		if ((remaining > 0) && (seconds > 0)) {
			this.rawcodeToCooldownExpireTime.put(key.getValue(),
					game.getGameTurnTick() + Math.max(0, remaining - CTimer.wholeSteps(seconds)));
			fireCooldownsChangedEvent();
		}
	}

	private void forgetOwnCooldown(final CAbility ability) {
		for (int i = this.ownCooldowns.size() - 1; i >= 0; i--) {
			if (this.ownCooldowns.get(i).ability == ability) {
				this.ownCooldowns.remove(i);
			}
		}
	}

	private CAbilityCooldown findOwnCooldown(final CAbility ability) {
		for (int i = 0, n = this.ownCooldowns.size(); i < n; i++) {
			if (this.ownCooldowns.get(i).ability == ability) {
				return this.ownCooldowns.get(i);
			}
		}
		return null;
	}

	/** @return the one before, to be put back after the power up acted */
	public CAbility setPowerUpAbility(final CAbility ability) {
		final CAbility before = this.powerUpAbility;
		this.powerUpAbility = ability;
		return before;
	}

	/** Whether the order is how a power up being picked up acts, which no script hears of (measured on 1.29). */
	boolean isPowerUpOrder(final COrder order) {
		return (this.powerUpAbility != null) && (order.getAbilityHandleId() == this.powerUpAbility.getHandleId());
	}

	public boolean hasOwnCooldown(final CAbility ability) {
		return findOwnCooldown(ability) != null;
	}

	/** What is left of the cooldown of this ability, which runs under the key unless it has one of its own. */
	public int getCooldownRemainingTicks(final CSimulation game, final CAbility ability, final War3ID key) {
		if ((ability != null) && (ability == this.powerUpAbility)) {
			// Measured on 1.29: a power up acts though its ability is cooling down.
			return 0;
		}
		final CAbilityCooldown own = findOwnCooldown(ability);
		return (own == null) ? getCooldownRemainingTicks(game, key)
				: Math.max(0, own.expireTime - game.getGameTurnTick());
	}

	public int getCooldownLengthDisplayTicks(final CSimulation game, final CAbility ability, final War3ID key) {
		final CAbilityCooldown own = findOwnCooldown(ability);
		return (own == null) ? getCooldownLengthDisplayTicks(game, key) : (own.expireTime - own.startTime);
	}

	/** A buff without an id (an ability whose data names no buff) has no cooldown. */
	public int getCooldownRemainingTicks(final CSimulation game, final War3ID abilityId) {
		if (abilityId == null) {
			return 0;
		}
		final int expireTime = this.rawcodeToCooldownExpireTime.get(abilityId.getValue(), -1);
		final int gameTurnTick = game.getGameTurnTick();
		if ((expireTime == -1) || (expireTime <= gameTurnTick)) {
			return 0;
		}
		return expireTime - gameTurnTick;
	}

	public int getCooldownLengthDisplayTicks(final CSimulation game, final War3ID abilityId) {
		if (abilityId == null) {
			return 0;
		}
		final int startTime = this.rawcodeToCooldownStartTime.get(abilityId.getValue(), -1);
		final int expireTime = this.rawcodeToCooldownExpireTime.get(abilityId.getValue(), -1);
		if ((startTime == -1) || (expireTime == -1)) {
			return 0;
		}
		return expireTime - startTime;
	}

	public boolean isRaisable() {
		return this.death.raisable;
	}

	public boolean isDecays() {
		return this.death.decays;
	}

	public boolean isNoUnitCollision() {
		return this.movement.noUnitCollision;
	}

	public boolean isNoBuildingCollision() {
		return this.movement.noBuildingCollision;
	}

	/** Whether the unit is a corpse raised by Animate Dead, which counts for neither food nor its player's units. */
	public boolean isAnimatedCorpse() {
		return this.death.animatedCorpse;
	}

	/**
	 * Whether the auras the unit carries reach others: illusions, raised corpses, invisible, burrowed
	 * and polymorphed units hand them out only if the constants say so.
	 */
	public boolean bestowsAuras(final CSimulation game) {
		return bestowsAurasInItsOwnForm(game) && (game.getGameplayConstants().isPolymorphedUnitsBestowAuras()
				|| !isUnitType(CUnitTypeJass.POLYMORPHED));
	}

	/** Whether only a polymorph, if anything, keeps the auras of the unit from others. */
	public boolean bestowsAurasInItsOwnForm(final CSimulation game) {
		final CGameplayConstants constants = game.getGameplayConstants();
		final byte invisLevels = this.visibility.invisLevels;
		return (!isIllusion() || constants.isIllusionsBestowAuras())
				&& (!isAnimatedCorpse() || constants.isAnimatedUnitsBestowAuras())
				&& (((invisLevels & 1) == 0) || constants.isInvisibleUnitsBestowAuras())
				&& (((invisLevels & 2) == 0) || constants.isBurrowedUnitsBestowAuras());
	}

	public void setRaisable(final boolean raisable) {
		this.death.raisable = raisable;
	}

	public void setDecays(final boolean decays) {
		this.death.decays = decays;
	}

	public void setMagicImmune(final boolean magicImmune) {
		this.magicImmune = magicImmune;
	}

	public boolean isMagicImmune() {
		return this.magicImmune;
	}

	public boolean isLimitedMagicImmune() {
		return this.limitedMagicImmune;
	}

	public boolean isMorphImmune() {
		return this.invulnerability.morphImmune;
	}

	public boolean isFalseDeath() {
		return this.death.falseDeath;
	}

	public void setFalseDeath(final boolean falseDeath) {
		this.death.falseDeath = falseDeath;
		this.death.reincarnationTimer = null;
		this.death.reincarnationEffect = null;
	}

	/** Of a unit that just fell and will be back by itself: what waits for that, to be ended if it does not come to it. */
	public void setReincarnation(final CTimer timer, final SimulationRenderComponent effect) {
		this.death.reincarnationTimer = timer;
		this.death.reincarnationEffect = effect;
	}

	public void setAutocastAbility(final CSimulation simulation, final CAutocastAbility autocastAbility) {
		if (this.autocastAbility != null && !this.autocastAbility.equals(autocastAbility)) {
			final CAutocastAbility turnedOff = this.autocastAbility;
			turnedOff.setAutoCastOn(simulation, this, false, false);
			cancelAutocastOrder(simulation, turnedOff);
		}
		if ((autocastAbility != null) && (this.autocastAbility != autocastAbility)
				&& isReplenish(autocastAbility.getBaseOrderId())) {
			// Measured on 1.29: Replenish just turned on looks for a target at once; the other autocasts wait for the
			// next look of their running 3 s.
			this.acquisition.nextIdleAutocastScanTick = simulation.getGameTurnTick();
			this.acquisition.autocastLookAtOnceTick = simulation.getGameTurnTick();
		}
		this.autocastAbility = autocastAbility;
	}

	private static boolean isReplenish(final int orderId) {
		return (orderId == OrderIds.replenish) || (orderId == OrderIds.replenishlife)
				|| (orderId == OrderIds.replenishmana);
	}

	/**
	 * Measured on 1.29: a cast the unit took up by itself ends the moment its autocast is turned off or another
	 * autocast takes over, also in the middle of a repeating cast such as Heal; a cast it was ordered to is not touched.
	 */
	private void cancelAutocastOrder(final CSimulation simulation, final CAutocastAbility ability) {
		final CBehavior current = this.orders.currentBehavior;
		if ((current != null) && current.isAutoOrder() && (current.getHighlightOrderId() == ability.getBaseOrderId())) {
			order(simulation, new COrderNoTarget(this.playerIndex, 0, OrderIds.stop, false), false, true);
		}
	}

	void updateSeenBy(final CSimulation simulation, final int playerCount, final long visionOfOwner) {
		CUnitVisibility.updateSeenBy(this, simulation, playerCount, visionOfOwner);
	}

	public boolean isSeenBy(final int playerIndex) {
		return (this.visibility.seenByPlayers & (1L << playerIndex)) != 0;
	}

	public boolean isVisible(final CSimulation simulation, final int toPlayerIndex) {
		return CUnitVisibility.isVisible(this, simulation, toPlayerIndex);
	}

	/**
	 * True while a revealing effect (Dust of Appearance) detects this invisible unit for the player. A paused unit
	 * that gave up its Ghost invisibility is still the invisible unit the effect was cast on.
	 */
	public boolean isRevealedTo(final int toPlayerIndex) {
		if ((this.visibility.detections & (1 << toPlayerIndex)) == 0) {
			return false;
		}
		if (this.visibility.invisLevels != 0) {
			return true;
		}
		if (!this.paused) {
			return false;
		}
		for (int i = 0, n = this.stateModBuffs.size(); i < n; i++) {
			final StateModBuff buff = this.stateModBuffs.get(i);
			if ((buff.getBuffType() == StateModBuffType.INVISIBLE) && (buff.getValue() != 0)
					&& ((buff.getValue() & StateModBuff.INVISIBLE_UNLESS_PAUSED) != 0)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * True while a detector or detecting fog modifier (Far Sight) covers an invisible unit's place for the player.
	 * Counts the invisibility a paused Shade still has for the detection check, though it no longer hides it from
	 * sight, and the invisibility of a unit whose fade is running (Permanent Invisibility restarted by an attack).
	 */
	public boolean isDetectedThroughFog(final CSimulation simulation, final int toPlayerIndex) {
		byte levels = 0;
		for (int i = 0, n = this.stateModBuffs.size(); i < n; i++) {
			final StateModBuff buff = this.stateModBuffs.get(i);
			if ((buff.getBuffType() == StateModBuffType.INVISIBLE) && (buff.getValue() != 0)) {
				levels |= (byte) buff.getValue();
			}
		}
		if ((levels == 0) && (this.fadeTimer != null) && this.fadeTimer.isRunning()) {
			levels = 1;
		}
		return (levels != 0) && simulation.getPlayer(toPlayerIndex).getFogOfWar().isDetecting(simulation,
				simulation.getPathingGrid(), getX(), getY(), levels);
	}

	public boolean hasUniqueFlag(String flag) {
		if (this.uniqueFlags != null) {
			return this.uniqueFlags.contains(flag);
		}
		return false;
	}

	public void addUniqueFlag(String flag) {
		if (this.uniqueFlags == null) {
			this.uniqueFlags = new ArrayList<>();
		}
		this.uniqueFlags.add(flag);
	}

	public void removeUniqueFlag(String flag) {
		if (this.uniqueFlags != null) {
			this.uniqueFlags.remove(flag);
		}
	}

	public boolean isSelectable(final CSimulation simulation, final int toPlayerIndex) {
		return ((this.visibility.unselectablePlayers & (1 << toPlayerIndex)) == 0);
	}

	public boolean isUntargetableBy(final int fromPlayerIndex) {
		return ((this.visibility.untargetablePlayers & (1 << fromPlayerIndex)) != 0);
	}

	public boolean isUnenumerable() {
		return this.unenumerable;
	}

	/** Whether the minimap leaves the unit out: a buff (Locust) or the Hide Minimap Display field. */
	/** Whether this building raises an attack alert: it carries the alarm ability and a script has not silenced it. */
	public boolean isAlarmActive() {
		return isBuilding() && !this.alarmIgnored && (getAbilityByRawcode(CUnitData.ALARM_ABILITY_ID) != null);
	}

	public boolean isAlarmIgnored() {
		return this.alarmIgnored;
	}

	public void setAlarmIgnored(final boolean alarmIgnored) {
		this.alarmIgnored = alarmIgnored;
	}

	public boolean isHideMinimapIcon() {
		return this.visibility.hideMinimapIcon || isHideOnMinimap();
	}

	public boolean isHideOnMinimap() {
		final byte field = this.visibility.hideOnMinimapField;
		return field == 0 ? this.unitType.isHideOnMinimap() : (field == 1);
	}

	public void setHideOnMinimap(final boolean hideOnMinimap) {
		this.visibility.hideOnMinimapField = hideOnMinimap ? (byte) 1 : (byte) 2;
	}

	/** Hide Hero Interface Icon: the hero has no button in the hero bar. */
	public boolean isHideHeroBar() {
		final byte field = this.visibility.hideHeroBarField;
		return field == 0 ? this.unitType.isHideHeroBar() : (field == 1);
	}

	public void setHideHeroBar(final boolean hideHeroBar) {
		SimThreadGuard.assertSim();
		this.visibility.hideHeroBarField = hideHeroBar ? (byte) 1 : (byte) 2;
	}

	/** Hide Hero Minimap Display: the minimap draws the hero as a unit, without the hero icon. */
	public boolean isHideHeroMinimap() {
		final byte field = this.visibility.hideHeroMinimapField;
		return field == 0 ? this.unitType.isHideHeroMinimap() : (field == 1);
	}

	public void setHideHeroMinimap(final boolean hideHeroMinimap) {
		SimThreadGuard.assertSim();
		this.visibility.hideHeroMinimapField = hideHeroMinimap ? (byte) 1 : (byte) 2;
	}

	/** Hide Hero Death Message: the hero's death gives no message to its owner and allies. */
	public boolean isHideHeroDeathMsg() {
		final byte field = this.visibility.hideHeroDeathMsgField;
		return field == 0 ? this.unitType.isHideHeroDeathMsg() : (field == 1);
	}

	public void setHideHeroDeathMsg(final boolean hideHeroDeathMsg) {
		SimThreadGuard.assertSim();
		this.visibility.hideHeroDeathMsgField = hideHeroDeathMsg ? (byte) 1 : (byte) 2;
	}

	/** UnitSetUsesAltIcon: the minimap shows the map's alternate icon (SetAltMinimapIcon) for this unit. */
	public boolean isUsesAltMinimapIcon() {
		return this.usesAltMinimapIcon;
	}

	public void setUsesAltMinimapIcon(final boolean usesAltMinimapIcon) {
		this.usesAltMinimapIcon = usesAltMinimapIcon;
	}

	final class CTimerUnitFade extends CTimer {
		private final StateModBuff stateModBuff;

		public CTimerUnitFade(final StateModBuff stateModBuff) {
			this.stateModBuff = stateModBuff;
		}

		@Override
		public void onFire(final CSimulation simulation) {
			addStateModBuff(this.stateModBuff);
			computeUnitState(simulation, StateModBuffType.INVISIBLE);
		}

	}
}
