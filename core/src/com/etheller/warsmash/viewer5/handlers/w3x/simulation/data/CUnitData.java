package com.etheller.warsmash.viewer5.handlers.w3x.simulation.data;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.units.ObjectData;
import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.util.SafeParse;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedTransient;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.SecondaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.SequenceUtils;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CGameplayConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitTypeRequirement;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUpgradeType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.HandleIdAllocator;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityDisableType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.GetAbilityByRawcodeVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.autocast.CAutocastAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.CAbilityHumanBuild;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.CAbilityNagaBuild;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.CAbilityNightElfBuild;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.CAbilityOrcBuild;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.CAbilityUndeadBuild;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CLevelingAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CPrimaryAttribute;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilitySellItems;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilitySellUnits;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.queue.CAbilityQueue;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.queue.CAbilityRally;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.queue.CAbilityReviveHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.sappers.CAbilityKaboom;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.CAbilityType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.upgrade.CAbilityUpgrade;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CRegenType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CUpgradeClass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CWeaponType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackInstant;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackMissile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackMissileBounce;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackMissileLine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackMissileSplash;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackNormal;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CBuildingPathingType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;

public class CUnitData {
	public static final War3ID ALARM_ABILITY_ID = War3ID.fromString("Aalr");
	private static final String MANA_INITIAL_AMOUNT = "mana0"; // replaced from 'umpi'
	private static final String PATHING_TEXTURE = "pathTex"; // replaced from 'upat'
	private static final String TINT_RED = "red"; // replaced from 'uclr'
	private static final String TINT_GREEN = "green"; // replaced from 'uclg'
	private static final String TINT_BLUE = "blue"; // replaced from 'uclb'
	private static final String MANA_MAXIMUM = "manaN"; // replaced from 'umpm'
	private static final String MANA_REGEN = "regenMana"; // replaced from 'umpr'
	private static final String HIT_POINT_MAXIMUM = "HP"; // replaced from 'uhpm'
	private static final String HIT_POINT_REGEN = "regenHP"; // replaced from 'uhpr'
	private static final String HIT_POINT_REGEN_TYPE = "regenType"; // replaced from 'uhrt'
	private static final String MOVEMENT_SPEED_BASE = "spd"; // replaced from 'umvs'
	private static final String MOVEMENT_SPEED_MAX = "maxSpd";
	private static final String MOVEMENT_SPEED_MIN = "minSpd";
	/** No unit moves faster than this, whatever its type or a spell says. */
	public static final int HIGHEST_UNIT_SPEED = 522;
	private static final String PROPULSION_WINDOW = "propWin"; // replaced from 'uprw'
	private static final String TURN_RATE = "turnRate"; // replaced from 'umvr'
	private static final String ORIENTATION_INTERPOLATION = "orientInterp"; // replaced from 'uori'
	private static final String OCCLUDER_HEIGHT = "occH"; // replaced from 'uocc'
	private static final String CARGO_SIZE = "cargoSize"; // replaced from 'ucar'
	private static final String IS_BLDG = "isbldg"; // replaced from 'ubdg'
	private static final String UNIT_SHADOW = "unitShadow"; // replaced from 'ushu'
	private static final String UBER_SPLAT = "uberSplat"; // replaced from 'uubs'
	private static final String PROPER_NAMES = "Propernames"; // replaced from 'upro'
	private static final String PROPER_NAMES_COUNT = "nameCount"; // replaced from 'upru'
	private static final String PROJECTILE_LAUNCH_X = "launchX"; // replaced from 'ulpx'
	private static final String PROJECTILE_LAUNCH_Y = "launchY"; // replaced from 'ulpy'
	private static final String PROJECTILE_LAUNCH_Z = "launchZ"; // replaced from 'ulpz'
	private static final String PROJECTILE_LAUNCH_SWIM_Z = "launchSwimZ"; // replaced from 'ulsz'
	private static final String ATTACKS_ENABLED = "weapsOn"; // replaced from 'uaen'
	private static final String ATTACK1_BACKSWING_POINT = "backSw1"; // replaced from 'ubs1'
	private static final String ATTACK1_DAMAGE_POINT = "dmgpt1"; // replaced from 'udp1'
	private static final String ATTACK1_AREA_OF_EFFECT_FULL_DMG = "Farea1"; // replaced from 'ua1f'
	private static final String ATTACK1_AREA_OF_EFFECT_HALF_DMG = "Harea1"; // replaced from 'ua1h'
	private static final String ATTACK1_AREA_OF_EFFECT_QUARTER_DMG = "Qarea1"; // replaced from 'ua1q'
	private static final String ATTACK1_AREA_OF_EFFECT_TARGETS = "splashTargs1"; // replaced from 'ua1p'
	private static final String ATTACK1_ATTACK_TYPE = "atkType1"; // replaced from 'ua1t'
	private static final String ATTACK1_COOLDOWN = "cool1"; // replaced from 'ua1c'
	private static final String ATTACK1_DMG_BASE = "dmgplus1"; // replaced from 'ua1b'
	private static final String ATTACK1_DAMAGE_FACTOR_HALF = "Hfact1"; // replaced from 'uhd1'
	private static final String ATTACK1_DAMAGE_FACTOR_QUARTER = "Qfact1"; // replaced from 'uqd1'
	private static final String ATTACK1_DAMAGE_LOSS_FACTOR = "damageLoss1"; // replaced from 'udl1'
	private static final String ATTACK1_DMG_DICE = "dice1"; // replaced from 'ua1d'
	private static final String ATTACK1_DMG_SIDES_PER_DIE = "sides1"; // replaced from 'ua1s'
	private static final String ATTACK1_DMG_SPILL_DIST = "spillDist1"; // replaced from 'usd1'
	private static final String ATTACK1_DMG_SPILL_RADIUS = "spillRadius1"; // replaced from 'usr1'
	private static final String ATTACK1_DMG_UPGRADE_AMT = "dmgUp1"; // replaced from 'udu1'
	private static final String ATTACK1_TARGET_COUNT = "targCount1"; // replaced from 'utc1'
	private static final String ATTACK1_PROJECTILE_ARC = "Missilearc"; // replaced from 'uma1'
	private static final String ATTACK1_MISSILE_ART = "Missileart"; // replaced from 'ua1m'
	private static final String ATTACK1_PROJECTILE_HOMING_ENABLED = "MissileHoming"; // replaced from 'umh1'
	private static final String ATTACK1_PROJECTILE_SPEED = "Missilespeed"; // replaced from 'ua1z'
	private static final String ATTACK1_RANGE = "rangeN1"; // replaced from 'ua1r'
	private static final String ATTACK1_RANGE_MOTION_BUFFER = "RngBuff1"; // replaced from 'urb1'
	private static final String ATTACK1_SHOW_UI = "showUI1"; // replaced from 'uwu1'
	private static final String ATTACK1_TARGETS_ALLOWED = "targs1"; // replaced from 'ua1g'
	private static final String ATTACK1_WEAPON_SOUND = "weapType1"; // replaced from 'ucs1'
	private static final String ATTACK1_WEAPON_TYPE = "weapTp1"; // replaced from 'ua1w'

	private static final String ATTACK2_BACKSWING_POINT = "backSw2"; // replaced from 'ubs2'
	private static final String ATTACK2_DAMAGE_POINT = "dmgpt2"; // replaced from 'udp2'
	private static final String ATTACK2_AREA_OF_EFFECT_FULL_DMG = "Farea2"; // replaced from 'ua2f'
	private static final String ATTACK2_AREA_OF_EFFECT_HALF_DMG = "Harea2"; // replaced from 'ua2h'
	private static final String ATTACK2_AREA_OF_EFFECT_QUARTER_DMG = "Qarea2"; // replaced from 'ua2q'
	private static final String ATTACK2_AREA_OF_EFFECT_TARGETS = "splashTargs2"; // replaced from 'ua2p'
	private static final String ATTACK2_ATTACK_TYPE = "atkType2"; // replaced from 'ua2t'
	private static final String ATTACK2_COOLDOWN = "cool2"; // replaced from 'ua2c'
	private static final String ATTACK2_DMG_BASE = "dmgplus2"; // replaced from 'ua2b'
	private static final String ATTACK2_DAMAGE_FACTOR_HALF = "Hfact2"; // replaced from 'uhd2'
	private static final String ATTACK2_DAMAGE_FACTOR_QUARTER = "Qfact2"; // replaced from 'uqd2'
	private static final String ATTACK2_DAMAGE_LOSS_FACTOR = "damageLoss2"; // replaced from 'udl2'
	private static final String ATTACK2_DMG_DICE = "dice2"; // replaced from 'ua2d'
	private static final String ATTACK2_DMG_SIDES_PER_DIE = "sides2"; // replaced from 'ua2s'
	private static final String ATTACK2_DMG_SPILL_DIST = "spillDist2"; // replaced from 'usd2'
	private static final String ATTACK2_DMG_SPILL_RADIUS = "spillRadius2"; // replaced from 'usr2'
	private static final String ATTACK2_DMG_UPGRADE_AMT = "dmgUp2"; // replaced from 'udu2'
	private static final String ATTACK2_TARGET_COUNT = "targCount2"; // replaced from 'utc2'
	private static final String ATTACK2_PROJECTILE_ARC = "Missilearc"; // replaced from 'uma2'
	private static final String ATTACK2_MISSILE_ART = "Missileart"; // replaced from 'ua2m'
	private static final String ATTACK2_PROJECTILE_HOMING_ENABLED = "MissileHoming"; // replaced from 'umh2'
	private static final String ATTACK2_PROJECTILE_SPEED = "Missilespeed"; // replaced from 'ua2z'
	private static final String ATTACK2_RANGE = "rangeN2"; // replaced from 'ua2r'
	private static final String ATTACK2_RANGE_MOTION_BUFFER = "RngBuff2"; // replaced from 'urb2'
	private static final String ATTACK2_SHOW_UI = "showUI2"; // replaced from 'uwu2'
	private static final String ATTACK2_TARGETS_ALLOWED = "targs2"; // replaced from 'ua2g'
	private static final String ATTACK2_WEAPON_SOUND = "weapType2"; // replaced from 'ucs2'
	private static final String ATTACK2_WEAPON_TYPE = "weapTp2"; // replaced from 'ua2w'

	private static final String CAST_BACKSWING_POINT = "castbsw"; // replaced from 'ucbs'
	private static final String CAST_POINT = "castpt"; // replaced from 'ucpt'

	private static final String ACQUISITION_RANGE = "acquire"; // replaced from 'uacq'
	private static final String MINIMUM_ATTACK_RANGE = "minRange"; // replaced from 'uamn'

	private static final String PROJECTILE_IMPACT_Z = "impactZ"; // replaced from 'uimz'
	private static final String PROJECTILE_IMPACT_SWIM_Z = "impactSwimZ"; // replaced from 'uisz'

	private static final String DEATH_TYPE = "deathType"; // replaced from 'udea'
	private static final String ARMOR_TYPE = "armor"; // replaced from 'uarm'

	private static final String DEFENSE = "def"; // replaced from 'udef'
	private static final String DEFENSE_TYPE = "defType"; // replaced from 'udty'
	private static final String DEFENSE_UPGRADE_BONUS = "defUp"; // replaced from 'udup'
	private static final String MOVE_HEIGHT = "moveHeight"; // replaced from 'umvh'
	private static final String MOVE_FLOOR = "moveFloor"; // replaced from 'umvf'
	private static final String MOVE_TYPE = "movetp"; // replaced from 'umvt'
	private static final String COLLISION_SIZE = "collision"; // replaced from 'ucol'
	private static final String CLASSIFICATION = "type"; // replaced from 'utyp'
	private static final String DEATH_TIME = "death"; // replaced from 'udtm'
	private static final String TARGETED_AS = "targType"; // replaced from 'utar'

	private static final String ABILITIES_DEFAULT_AUTO = "auto"; // replaced from 'uabi'
	private static final String ABILITIES_NORMAL = "abilList"; // replaced from 'uabi'
	private static final String ABILITIES_HERO = "heroAbilList"; // replaced from 'uhab'

	private static final String STRUCTURES_BUILT = "Builds"; // replaced from 'ubui'
	private static final String UNITS_TRAINED = "Trains"; // replaced from 'utra'
	private static final String UNITS_SOLD = "Sellunits";
	private static final String DEPENDENCY_EQUIVALENTS = "DependencyOr";
	private static final String RESEARCHES_AVAILABLE = "Researches"; // replaced from 'ures'
	private static final String UPGRADES_USED = "upgrades"; // replaced from 'upgr'
	private static final String UPGRADES_TO = "Upgrade"; // replaced from 'uupt'
	private static final String ITEMS_SOLD = "Sellitems"; // replaced from 'usei'
	private static final String ITEMS_MADE = "Makeitems"; // replaced from 'umki'
	private static final String REVIVES_HEROES = "Revive"; // replaced from 'urev'
	private static final String UNIT_RACE = "race"; // replaced from 'urac'

	public static final String REQUIRES = "Requires"; // replaced from 'ureq'
	public static final String REQUIRES_AMOUNT = "Requiresamount"; // replaced from 'urqa'
	private static final String REQUIRES_TIER_COUNT = "Requirescount"; // replaced from 'urqc'
	private static final String[] REQUIRES_TIER_X = { "Requires1", "Requires2", // replaced from 'urq1'
			"Requires3", "Requires4", "Requires5", "Requires6", // replaced from 'urq3'
			"Requires7", "Requires8", "Requires9" }; // replaced from 'urq7'

	private static final String GOLD_COST = "goldcost"; // replaced from 'ugol'
	private static final String LUMBER_COST = "lumbercost"; // replaced from 'ulum'
	private static final String BUILD_TIME = "bldtm"; // replaced from 'ubld'
	private static final String FOOD_USED = "fused"; // replaced from 'ufoo'
	private static final String FOOD_MADE = "fmade"; // replaced from 'ufma'
	private static final String GOLD_REPAIR_COST = "goldRep";
	private static final String LUMBER_REPAIR_COST = "lumberRep";
	private static final String REPAIR_TIME = "reptm";

	private static final String REQUIRE_PLACE = "requirePlace"; // replaced from 'upar'
	private static final String PREVENT_PLACE = "preventPlace"; // replaced from 'upap'

	private static final String UNIT_LEVEL = "level"; // replaced from 'ulev'

	private static final String STR = "STR"; // replaced from 'ustr'
	private static final String STR_PLUS = "STRplus"; // replaced from 'ustp'
	private static final String AGI = "AGI"; // replaced from 'uagi'
	private static final String AGI_PLUS = "AGIplus"; // replaced from 'uagp'
	private static final String INT = "INT"; // replaced from 'uint'
	private static final String INT_PLUS = "INTplus"; // replaced from 'uinp'
	private static final String PRIMARY_ATTRIBUTE = "Primary"; // replaced from 'upra'

	private static final String CAN_FLEE = "canFlee"; // replaced from 'ufle'
	private static final String CAN_SLEEP = "canSleep";
	private static final String HIDE_ON_MINIMAP = "hideOnMinimap"; // replaced from 'uhom'
	private static final String SELECTION_CIRCLE_ON_WATER = "selCircOnWater"; // replaced from 'usew'
	private static final String HIDE_HERO_BAR = "hideHeroBar"; // replaced from 'uhhb'
	private static final String HIDE_HERO_MINIMAP = "hideHeroMinimap"; // replaced from 'uhhm'
	private static final String HIDE_HERO_DEATH_MSG = "hideHeroDeathMsg"; // replaced from 'uhhd'
	private static final String STOCK_MAX = "stockMax"; // replaced from 'usma'
	private static final String STOCK_REPLENISH_INTERVAL = "stockRegen"; // replaced from 'usrg'
	private static final String STOCK_START_DELAY = "stockStart"; // replaced from 'usst'
	private static final String STOCK_INITIAL = "stockInitial"; // replaced from 'usit'
	private static final String PRIORITY = "prio"; // replaced from 'upri'

	private static final String POINT_VALUE = "points"; // replaced from 'upoi'

	private static final String CAN_BE_BUILT_ON_THEM = "isBuildOn"; // replaced from 'uibo'
	private static final String CAN_BUILD_ON_ME = "canBuildOn"; // replaced from 'ucbo'

	private static final String SIGHT_RADIUS_DAY = "sight"; // replaced from 'usid'
	private static final String SIGHT_RADIUS_NIGHT = "nsight"; // replaced from 'usin'
	private static final String EXTENDED_LOS = "fatLOS"; // replaced from 'ulos'

	private static final String GOLD_BOUNTY_AWARDED_BASE = "bountyplus"; // replaced from 'ubba'
	private static final String GOLD_BOUNTY_AWARDED_DICE = "bountydice"; // replaced from 'ubdi'
	private static final String GOLD_BOUNTY_AWARDED_SIDES = "bountysides"; // replaced from 'ubsi'

	private static final String LUMBER_BOUNTY_AWARDED_BASE = "lumberbountyplus"; // replaced from 'ulba'
	private static final String LUMBER_BOUNTY_AWARDED_DICE = "lumberbountydice"; // replaced from 'ulbd'
	private static final String LUMBER_BOUNTY_AWARDED_SIDES = "lumberbountysides"; // replaced from 'ulbs'

	private static final String NEUTRAL_BUILDING_SHOW_ICON = "nbmmIcon";

	private static final String TILESETS = "tilesets";
	private static final String SPECIAL = "special";

	private final CGameplayConstants gameplayConstants;
	private final ObjectData unitData;
	private final Map<War3ID, CUnitType> unitIdToUnitType = new HashMap<>();
	private Map<War3ID, CUnitType> unitIdToUnitTypeLightweight = new HashMap<>();
	private final Map<War3ID, int[]> unitIdToStockData = new HashMap<>();
	/** The type each legacy name stands for in a script, or null until a script asks for one. */
	private Map<String, War3ID> jassLegacyNameToUnitId;
	/** The first type of each legacy name with any case of its letters, for a name no type has as written. */
	private Map<String, War3ID> jassLegacyNameToUnitIdAnyCase;
	private final Map<War3ID, List<War3ID>> unitIdToTechEquivalents = new HashMap<>();
	private Map<War3ID, String> techEquivalentNames = Collections.emptyMap();
	private Map<War3ID, List<War3ID>> unitIdToUpgradedFrom;
	private int lightweightScannedKeyCount = -1;
	@SavedTransient
	private transient Iterator<String> lightweightScan;
	private final CAbilityData abilityData;
	private final CUpgradeData upgradeData;
	private CItemData itemData;
	private final CPathingTextures pathingTextures;
	private final int mapGameVersion;
	private final int gameVersion;

	public CUnitData(final CGameplayConstants gameplayConstants, final ObjectData unitData,
			final CAbilityData abilityData, final CUpgradeData upgradeData,
			final CPathingTextures pathingTextures, final int mapGameVersion, final int gameVersion) {
		this.gameplayConstants = gameplayConstants;
		this.mapGameVersion = mapGameVersion;
		this.gameVersion = gameVersion;
		this.unitData = unitData;
		this.abilityData = abilityData;
		this.upgradeData = upgradeData;
		this.pathingTextures = pathingTextures;
	}

	public CUnit create(final CSimulation simulation, final int playerIndex, final War3ID typeId, final float x,
			final float y, final float facing, final ArgbImage buildingPathingPixelMap,
			final HandleIdAllocator handleIdAllocator, final int editorConfigHitPointPercent,
			final int editorConfigManaAmount) {
		final GameObject unitType = this.unitData.get(typeId.asStringValue());
		final int handleId = handleIdAllocator.createHandleId();

		final CUnitType unitTypeInstance = getUnitTypeInstance(typeId, buildingPathingPixelMap, unitType);
		final float life = editorConfigHitPointPercent > 0
				? unitTypeInstance.getMaxLife() * (editorConfigHitPointPercent / 100f)
				: unitTypeInstance.getMaxLife();
		final float lifeRegen = unitTypeInstance.getLifeRegen();
		final int manaInitial = unitTypeInstance.getManaInitial();
		final int manaMaximum = unitTypeInstance.getManaMaximum();
		final int speed = unitTypeInstance.getSpeed();
		float maxSpeed = unitTypeInstance.getMaxSpeed();
		if (maxSpeed == 0) {
			maxSpeed = unitTypeInstance.isBuilding() ? simulation.getGameplayConstants().getMaxBldgSpeed()
					: simulation.getGameplayConstants().getMaxUnitSpeed();
		}
		float minSpeed = unitTypeInstance.getMinSpeed();
		if (minSpeed == 0) {
			minSpeed = unitTypeInstance.isBuilding() ? simulation.getGameplayConstants().getMinBldgSpeed()
					: simulation.getGameplayConstants().getMinUnitSpeed();
		}

		final CUnit unit = new CUnit(handleId, playerIndex, x, y, life, typeId, facing,
				editorConfigManaAmount >= 0 ? editorConfigManaAmount : manaInitial, unitTypeInstance.getMaxLife(),
				lifeRegen, manaMaximum, speed, maxSpeed, minSpeed, unitTypeInstance);
		return unit;
	}

	public void applyPlayerUpgradesToUnit(final CSimulation simulation, final int playerIndex,
			final CUnitType unitTypeInstance, final CUnit unit) {
		final CPlayer player = simulation.getPlayer(playerIndex);
		for (final War3ID upgradeId : unitTypeInstance.getUpgradesUsed()) {
			applyPlayerUpgradeToUnit(simulation, player, upgradeId, unit);
		}
		for (final War3ID upgradeId : this.upgradeData.getIdsForAllUnits()) {
			if (!unitTypeInstance.getUpgradesUsed().contains(upgradeId)) {
				applyPlayerUpgradeToUnit(simulation, player, upgradeId, unit);
			}
		}
	}

	private void applyPlayerUpgradeToUnit(final CSimulation simulation, final CPlayer player, final War3ID upgradeId,
			final CUnit unit) {
		final int techtreeUnlocked = player.getTechtreeUnlocked(upgradeId);
		if (techtreeUnlocked > 0) {
			final CUpgradeType upgradeType = this.upgradeData.getType(upgradeId);
			if (upgradeType != null) {
				upgradeType.apply(simulation, unit, techtreeUnlocked);
			}
		}
	}

	public void unapplyPlayerUpgradesToUnit(final CSimulation simulation, final int playerIndex,
			final CUnitType unitTypeInstance, final CUnit unit) {
		final CPlayer player = simulation.getPlayer(playerIndex);
		for (final War3ID upgradeId : unitTypeInstance.getUpgradesUsed()) {
			unapplyPlayerUpgradeFromUnit(simulation, player, upgradeId, unit);
		}
		for (final War3ID upgradeId : this.upgradeData.getIdsForAllUnits()) {
			if (!unitTypeInstance.getUpgradesUsed().contains(upgradeId)) {
				unapplyPlayerUpgradeFromUnit(simulation, player, upgradeId, unit);
			}
		}
	}

	private void unapplyPlayerUpgradeFromUnit(final CSimulation simulation, final CPlayer player,
			final War3ID upgradeId, final CUnit unit) {
		final int techtreeUnlocked = player.getTechtreeUnlocked(upgradeId);
		if (techtreeUnlocked > 0) {
			final CUpgradeType upgradeType = this.upgradeData.getType(upgradeId);
			if (upgradeType != null) {
				upgradeType.unapply(simulation, unit, techtreeUnlocked);
			}
		}
	}

	/** Every unit owns copies of its type's attacks, because upgrades and scripts change them per unit. */
	private static void giveUnitItsOwnAttacks(final CUnit unit, final CUnitType unitTypeInstance) {
		final List<CUnitAttack> unitSpecificAttacks = new ArrayList<>();
		for (final CUnitAttack attack : unitTypeInstance.getAttacks()) {
			unitSpecificAttacks.add(attack.copy());
		}
		unit.setUnitSpecificAttacks(unitSpecificAttacks);
		unit.setUnitSpecificCurrentAttacks(
				getEnabledAttacks(unitSpecificAttacks, unitTypeInstance.getAttacksEnabled()));
	}

	/**
	 * The autocast the type names is on. Measured on 1.29: the Kaboom of a unit of Neutral Hostile is on as it is made, that
	 * of a player's unit is off.
	 */
	private static boolean isAutocastOnAsMade(final CSimulation simulation, final CUnit unit, final War3ID defaultAutocast,
			final War3ID abilityId, final CAbility ability) {
		return ability instanceof CAbilityKaboom ? simulation.isNeutralAggressive(unit.getPlayerIndex())
				: abilityId.equals(defaultAutocast);
	}

	/**
	 * The entry of the type's ability list that starts with its autocast on. The type names the base code of the spell
	 * (Anhe) where the list holds a variant of it (Anh1).
	 */
	private War3ID findDefaultAutocast(final CUnitType type) {
		final War3ID named = type.getDefaultAutocastAbility();
		if (named != null) {
			for (final War3ID listed : type.getAbilityList()) {
				if (listed.equals(named)) {
					return listed;
				}
				final CAbilityType<?> abilityType = this.abilityData.getAbilityType(listed);
				if ((abilityType != null) && named.equals(abilityType.getCode())) {
					return listed;
				}
			}
		}
		return null;
	}

	public void addDefaultAbilitiesToUnit(final CSimulation simulation, final HandleIdAllocator handleIdAllocator,
			final CUnitType unitTypeInstance, final boolean resetMana, final int manaInitial, final int speed,
			final CUnit unit) {
		if (speed > 0) {
			unit.add(simulation, new CAbilityMove(handleIdAllocator.createId()));
		}
		giveUnitItsOwnAttacks(unit, unitTypeInstance);
		if (!unit.getCurrentAttacks().isEmpty()) {
			unit.add(simulation, new CAbilityAttack(handleIdAllocator.createId()));
		}
		final List<War3ID> structuresBuilt = unitTypeInstance.getStructuresBuilt();
		if (!structuresBuilt.isEmpty()) {
			switch (unitTypeInstance.getRace()) {
			case ORC:
				unit.add(simulation, new CAbilityOrcBuild(handleIdAllocator.createId(), structuresBuilt));
				break;
			case HUMAN:
				unit.add(simulation, new CAbilityHumanBuild(handleIdAllocator.createId(), structuresBuilt));
				break;
			case UNDEAD:
				unit.add(simulation, new CAbilityUndeadBuild(handleIdAllocator.createId(), structuresBuilt));
				break;
			case NIGHTELF:
				unit.add(simulation, new CAbilityNightElfBuild(handleIdAllocator.createId(), structuresBuilt));
				break;
			case NAGA:
				unit.add(simulation, new CAbilityNagaBuild(handleIdAllocator.createId(), structuresBuilt));
				break;
			case CREEPS:
			case CRITTERS:
			case DEMON:
			case OTHER:
				unit.add(simulation, new CAbilityOrcBuild(handleIdAllocator.createId(), structuresBuilt));
				break;
			}
		}
		final List<War3ID> unitsTrained = unitTypeInstance.getUnitsTrained();
		final List<War3ID> researchesAvailable = unitTypeInstance.getResearchesAvailable();
		final List<War3ID> upgradesTo = unitTypeInstance.getUpgradesTo();
		final List<War3ID> itemsSold = unitTypeInstance.getItemsSold();
		final List<War3ID> itemsMade = unitTypeInstance.getItemsMade();
		if (!unitsTrained.isEmpty() || !researchesAvailable.isEmpty()) {
			unit.add(simulation, new CAbilityQueue(handleIdAllocator.createId(), unitsTrained, researchesAvailable));
		}
		if (!upgradesTo.isEmpty()) {
			unit.add(simulation, new CAbilityUpgrade(handleIdAllocator.createId(), upgradesTo));
		}
		if (!itemsSold.isEmpty()) {
			unit.add(simulation, new CAbilitySellItems(handleIdAllocator.createId(), itemsSold, false));
		}
		final List<War3ID> unitsSold = unitTypeInstance.getUnitsSold();
		if (!unitsSold.isEmpty()) {
			unit.add(simulation, new CAbilitySellUnits(handleIdAllocator.createId(), unitsSold));
		}
		if (!itemsMade.isEmpty()) {
			unit.add(simulation, new CAbilitySellItems(handleIdAllocator.createId(), itemsMade, true));
		}
		if (unitTypeInstance.isRevivesHeroes()) {
			unit.add(simulation, new CAbilityReviveHero(handleIdAllocator.createId()));
		}
		if (!unitsTrained.isEmpty() || unitTypeInstance.isRevivesHeroes()) {
			unit.add(simulation, new CAbilityRally(handleIdAllocator.createId()));
		}
		if (unitTypeInstance.isHero()) {
			final List<War3ID> heroAbilityList = unitTypeInstance.getHeroAbilityList();
			unit.add(simulation, new CAbilityHero(handleIdAllocator.createId(), heroAbilityList));
			// reset initial mana after the value is adjusted for hero data
			unit.setMana(manaInitial);
		}
		final War3ID defaultAutocast = findDefaultAutocast(unitTypeInstance);
		for (final War3ID ability : unitTypeInstance.getAbilityList()) {
			final CLevelingAbility existingAbility = unit
					.getAbility(GetAbilityByRawcodeVisitor.getInstance().reset(ability));
			if ((existingAbility == null) || !existingAbility.isPermanent()) {
				final CAbility createAbility = this.abilityData.createAbility(ability, handleIdAllocator.createId());
				if (createAbility != null) {
					unit.add(simulation, createAbility);
				}
				if ((createAbility instanceof CAutocastAbility)
						&& isAutocastOnAsMade(simulation, unit, defaultAutocast, ability, createAbility)) {
					((CAutocastAbility) createAbility).setAutoCastOn(simulation, unit, true, true);
				}
			}
			else {
				if (ability.equals(defaultAutocast)
						&& (existingAbility instanceof CAutocastAbility)) {
					((CAutocastAbility) existingAbility).setAutoCastOn(simulation, unit, true, true);
				}
			}
		}

		if (unitTypeInstance.isBuilding() && (unit.getAbilityByRawcode(ALARM_ABILITY_ID) == null)) {
			unit.add(simulation, this.abilityData.createAbility(ALARM_ABILITY_ID, handleIdAllocator.createId()));
		}

		if (unitTypeInstance.isHero() && simulation.isMapReignOfChaos()
				&& (unit.getFirstAbilityOfType(CAbilityInventory.class) == null)) {
			unit.add(simulation,
					simulation.getAbilityData().createAbility(War3ID.fromString("AInv"), handleIdAllocator.createId()));
		}
	}

	public void addMissingDefaultAbilitiesToUnit(final CSimulation simulation,
			final HandleIdAllocator handleIdAllocator, final CUnitType unitTypeInstance, final boolean resetMana,
			final int manaInitial, final float speed, final CUnit unit) {
		final CAbilityMove preMove = unit.getFirstAbilityOfType(CAbilityMove.class);
		if ((speed > 0) && (preMove == null)) {
			unit.add(simulation, new CAbilityMove(handleIdAllocator.createId()));
		}
		if ((speed <= 0) && (preMove != null)) {
			unit.remove(simulation, preMove);
		}
		giveUnitItsOwnAttacks(unit, unitTypeInstance);
		final CAbilityAttack preAttack = unit.getFirstAbilityOfType(CAbilityAttack.class);
		if (!unit.getCurrentAttacks().isEmpty() && (preAttack == null)) {
			unit.add(simulation, new CAbilityAttack(handleIdAllocator.createId()));
		}
		final List<War3ID> structuresBuilt = unitTypeInstance.getStructuresBuilt();
		if (!structuresBuilt.isEmpty()) {
			switch (unitTypeInstance.getRace()) {
			case ORC:
				unit.add(simulation, new CAbilityOrcBuild(handleIdAllocator.createId(), structuresBuilt));
				break;
			case HUMAN:
				unit.add(simulation, new CAbilityHumanBuild(handleIdAllocator.createId(), structuresBuilt));
				break;
			case UNDEAD:
				unit.add(simulation, new CAbilityUndeadBuild(handleIdAllocator.createId(), structuresBuilt));
				break;
			case NIGHTELF:
				unit.add(simulation, new CAbilityNightElfBuild(handleIdAllocator.createId(), structuresBuilt));
				break;
			case NAGA:
				unit.add(simulation, new CAbilityNagaBuild(handleIdAllocator.createId(), structuresBuilt));
				break;
			case CREEPS:
			case CRITTERS:
			case DEMON:
			case OTHER:
				unit.add(simulation, new CAbilityOrcBuild(handleIdAllocator.createId(), structuresBuilt));
				break;
			}
		}
		final List<War3ID> unitsTrained = unitTypeInstance.getUnitsTrained();
		final List<War3ID> researchesAvailable = unitTypeInstance.getResearchesAvailable();
		final List<War3ID> upgradesTo = unitTypeInstance.getUpgradesTo();
		final List<War3ID> itemsSold = unitTypeInstance.getItemsSold();
		final List<War3ID> itemsMade = unitTypeInstance.getItemsMade();
		if (!unitsTrained.isEmpty() || !researchesAvailable.isEmpty()) {
			unit.add(simulation, new CAbilityQueue(handleIdAllocator.createId(), unitsTrained, researchesAvailable));
		}
		if (!upgradesTo.isEmpty()) {
			unit.add(simulation, new CAbilityUpgrade(handleIdAllocator.createId(), upgradesTo));
		}
		if (!itemsSold.isEmpty()) {
			unit.add(simulation, new CAbilitySellItems(handleIdAllocator.createId(), itemsSold, false));
		}
		final List<War3ID> unitsSold = unitTypeInstance.getUnitsSold();
		if (!unitsSold.isEmpty()) {
			unit.add(simulation, new CAbilitySellUnits(handleIdAllocator.createId(), unitsSold));
		}
		if (!itemsMade.isEmpty()) {
			unit.add(simulation, new CAbilitySellItems(handleIdAllocator.createId(), itemsMade, true));
		}
		if (unitTypeInstance.isRevivesHeroes()) {
			unit.add(simulation, new CAbilityReviveHero(handleIdAllocator.createId()));
		}
		if (!unitsTrained.isEmpty() || unitTypeInstance.isRevivesHeroes()) {
			unit.add(simulation, new CAbilityRally(handleIdAllocator.createId()));
		}
		if (unitTypeInstance.isHero()) {
			if (unit.getFirstAbilityOfType(CAbilityHero.class) != null) {
				final CAbilityHero abil = unit.getFirstAbilityOfType(CAbilityHero.class);
				if (abil.isDisabled()) {
					abil.setDisabled(false, CAbilityDisableType.TRANSFORMATION);
					abil.setIconShowing(true);
					for (final CAbility habl : abil.getLearnedHeroAbilities()) {
						unit.add(simulation, habl);
					}
					abil.unlearnForLevelsLostInForm(simulation, unit);
				}
				abil.setHeroName(unitTypeInstance);
//				abil.setSkillsAvailable(heroAbilityList);
				abil.calculateDerivatedFields(simulation, unit);
			}
			else {
				final List<War3ID> heroAbilityList = unitTypeInstance.getHeroAbilityList();
				final CAbilityHero abil = new CAbilityHero(handleIdAllocator.createId(), heroAbilityList);
				unit.add(simulation, abil);
				// reset initial mana after the value is adjusted for hero data
				unit.setMana(manaInitial);
			}
		}
		else {
			if (unit.getFirstAbilityOfType(CAbilityHero.class) != null) {
				final CAbilityHero abil = unit.getFirstAbilityOfType(CAbilityHero.class);
//				abil.setSkillsAvailable(heroAbilityList);
				abil.calculateDerivatedFields(simulation, unit);
				abil.setDisabled(true, CAbilityDisableType.TRANSFORMATION);
				abil.setIconShowing(false);
				for (final CAbility habl : abil.getLearnedHeroAbilities()) {
					// The change of form has taken off most of them; one taken off twice would take its bonus twice.
					if (unit.getAbilities().contains(habl)) {
						unit.remove(simulation, habl);
					}
				}
			}
		}
		final War3ID defaultAutocast = findDefaultAutocast(unitTypeInstance);
		for (final War3ID ability : unitTypeInstance.getAbilityList()) {
			final CLevelingAbility existingAbility = unit
					.getAbility(GetAbilityByRawcodeVisitor.getInstance().reset(ability));
			if ((existingAbility == null)) {
				final CAbility createAbility = this.abilityData.createAbility(ability, handleIdAllocator.createId());
				if (createAbility != null) {
					unit.add(simulation, createAbility);
				}
				if ((createAbility instanceof CAutocastAbility)
						&& isAutocastOnAsMade(simulation, unit, defaultAutocast, ability, createAbility)) {
					((CAutocastAbility) createAbility).setAutoCastOn(simulation, unit, true, true);
				}
			}
			else {
				if (ability.equals(defaultAutocast)
						&& (existingAbility instanceof CAutocastAbility)) {
					((CAutocastAbility) existingAbility).setAutoCastOn(simulation, unit, true, true);
				}
			}
		}

		if (unitTypeInstance.isHero() && simulation.isMapReignOfChaos()
				&& (unit.getFirstAbilityOfType(CAbilityInventory.class) == null)) {
			unit.add(simulation,
					simulation.getAbilityData().createAbility(War3ID.fromString("AInv"), handleIdAllocator.createId()));
		}
	}

	private CUnitType getUnitTypeInstance(final War3ID typeId, final ArgbImage buildingPathingPixelMap,
			final GameObject unitType) {
		CUnitType unitTypeInstance = this.unitIdToUnitType.get(typeId);
		if (unitTypeInstance == null) {
			unitTypeInstance = parseUnitType(typeId, buildingPathingPixelMap, unitType);
			this.unitIdToUnitType.put(typeId, unitTypeInstance);
			this.unitIdToUnitTypeLightweight.put(typeId, unitTypeInstance);
		}
		return unitTypeInstance;
	}

	/** A type's own speed limit, held within what the game allows; 0 stands for the game's default. */
	static int speedLimit(final int limit) {
		return limit == 0 ? 0 : Math.max(1, Math.min(HIGHEST_UNIT_SPEED, limit));
	}

	private CUnitType parseUnitType(final War3ID typeId, final ArgbImage buildingPathingPixelMap,
			final GameObject unitType) {
		final String legacyName = getLegacyName(unitType);
		final int life = unitType.getFieldAsInteger(HIT_POINT_MAXIMUM, 0);
		final float lifeRegen = unitType.getFieldAsFloat(HIT_POINT_REGEN, 0);
		final CRegenType lifeRegenType = CRegenType
				.parseRegenType(unitType.getFieldAsString(HIT_POINT_REGEN_TYPE, 0));
		final int manaInitial = unitType.getFieldAsInteger(MANA_INITIAL_AMOUNT, 0);
		final int manaMaximum = unitType.getFieldAsInteger(MANA_MAXIMUM, 0);
		final float manaRegen = unitType.getFieldAsFloat(MANA_REGEN, 0);
		final int speed = unitType.getFieldAsInteger(MOVEMENT_SPEED_BASE, 0);
		final int maxSpeed = speedLimit(unitType.getFieldAsInteger(MOVEMENT_SPEED_MAX, 0));
		final int minSpeed = speedLimit(unitType.getFieldAsInteger(MOVEMENT_SPEED_MIN, 0));
		final int defense = unitType.getFieldAsInteger(DEFENSE, 0);
		final String defaultAutocastAbility = unitType.getFieldAsString(ABILITIES_DEFAULT_AUTO, 0);
		final List<String> abilityListString = unitType.getFieldAsList(ABILITIES_NORMAL);
		final List<String> heroAbilityListString = unitType.getFieldAsList(ABILITIES_HERO);
		final int unitLevel = unitType.getFieldAsInteger(UNIT_LEVEL, 0);
		final int priority = unitType.getFieldAsInteger(PRIORITY, 0);
		final int defenseUpgradeBonus = unitType.getFieldAsInteger(DEFENSE_UPGRADE_BONUS, 0);

		final float moveHeight = unitType.getFieldAsFloat(MOVE_HEIGHT, 0);
		final float moveFloor = unitType.getFieldAsFloat(MOVE_FLOOR, 0);
		final String movetp = unitType.getFieldAsString(MOVE_TYPE, 0);
		final float collisionSize = unitType.getFieldAsFloat(COLLISION_SIZE, 0);
		final float propWindow = unitType.getFieldAsFloat(PROPULSION_WINDOW, 0);
		final float turnRate = unitType.getFieldAsFloat(TURN_RATE, 0);

		final boolean canFlee = unitType.getFieldAsBoolean(CAN_FLEE, 0);

		final boolean canBeBuiltOnThem = unitType.getFieldAsBoolean(CAN_BE_BUILT_ON_THEM, 0);
		final boolean canBuildOnMe = unitType.getFieldAsBoolean(CAN_BUILD_ON_ME, 0);

		final float strPlus = unitType.getFieldAsFloat(STR_PLUS, 0);
		final float agiPlus = unitType.getFieldAsFloat(AGI_PLUS, 0);
		final float intPlus = unitType.getFieldAsFloat(INT_PLUS, 0);

		final int strength = unitType.getFieldAsInteger(STR, 0);
		final int agility = unitType.getFieldAsInteger(AGI, 0);
		final int intelligence = unitType.getFieldAsInteger(INT, 0);
		final CPrimaryAttribute primaryAttribute = CPrimaryAttribute
				.parsePrimaryAttribute(unitType.getFieldAsString(PRIMARY_ATTRIBUTE, 0));

		final String properNames = unitType.getField(PROPER_NAMES);
		final int properNamesCount = unitType.getFieldAsInteger(PROPER_NAMES_COUNT, 0);

		final boolean isBldg = unitType.getFieldAsBoolean(IS_BLDG, 0);
		PathingGrid.MovementType movementType = PathingGrid.getMovementType(movetp);
		if (movementType == null) {
			movementType = MovementType.DISABLED;
		}
		final String textFileName = unitType.getTextFileName();
		// Measured on 1.29: a unit type the text files give no name.
		final String unitName = textFileName == null ? WarsmashConstants.DEFAULT_STRING : textFileName;
		final float acquisitionRange = unitType.getFieldAsFloat(ACQUISITION_RANGE, 0);
		// note: uamn expected type int below, not exactly sure why that decision was
		// made but I'll support it
		final float minimumAttackRange = unitType.getFieldAsInteger(MINIMUM_ATTACK_RANGE, 0);
		final EnumSet<CTargetType> targetedAs = CTargetType
				.parseTargetTypeSet(unitType.getFieldAsList(TARGETED_AS));
		final List<String> classificationStringList = unitType.getFieldAsList(CLASSIFICATION);
		final EnumSet<CUnitClassification> classifications = EnumSet.noneOf(CUnitClassification.class);
		if (!classificationStringList.isEmpty()) {
			for (final String unitEditorKey : classificationStringList) {
				final CUnitClassification unitClassification = CUnitClassification
						.parseUnitClassification(unitEditorKey);
				if (unitClassification != null) {
					classifications.add(unitClassification);
				}
			}
		}
		final List<CUnitAttack> attacks = new ArrayList<>();
		final int attacksEnabled = unitType.getFieldAsInteger(ATTACKS_ENABLED, 0);
			try {
				attacks.add(parseAttack(unitType, ATTACK_ONE_KEYS, null, attacks, SequenceUtils.ONE));
			}
			catch (final Exception exc) {
				Log.error("Attack 1 failed to parse with: " + exc.getClass() + ":" + exc.getMessage());
			}
			try {
				attacks.add(parseAttack(unitType, ATTACK_TWO_KEYS, ATTACK_ONE_KEYS, attacks, SequenceUtils.TWO));
			}
			catch (final Exception exc) {
				Log.error("Attack 2 failed to parse with: " + exc.getClass() + ":" + exc.getMessage());
			}
		final List<CUnitAttack> enabledAttacks = getEnabledAttacks(attacks, attacksEnabled);
		final int deathType = unitType.getFieldAsInteger(DEATH_TYPE, 0);
		final boolean raise = (deathType & 0x1) != 0;
		final boolean decay = (deathType & 0x2) != 0;
		final String armorType = unitType.getFieldAsString(ARMOR_TYPE, 0);
		final float impactZ = unitType.getFieldAsFloat(PROJECTILE_IMPACT_Z, 0);
		final CDefenseType defenseType = CDefenseType.parseDefenseType(unitType.getFieldAsString(DEFENSE_TYPE, 0));
		final float deathTime = unitType.getFieldAsFloat(DEATH_TIME, 0);
		final int goldCost = unitType.getFieldAsInteger(GOLD_COST, 0);
		final int lumberCost = unitType.getFieldAsInteger(LUMBER_COST, 0);
		final int buildTime = (int) Math
				.ceil(unitType.getFieldAsInteger(BUILD_TIME, 0) * WarsmashConstants.GAME_SPEED_TIME_FACTOR);
		final int goldRepairCost = unitType.getFieldAsInteger(GOLD_REPAIR_COST, 0);
		final int lumberRepairCost = unitType.getFieldAsInteger(LUMBER_REPAIR_COST, 0);
		final int repairTime = (int) Math
				.ceil(unitType.getFieldAsInteger(REPAIR_TIME, 0) * WarsmashConstants.GAME_SPEED_TIME_FACTOR);
		final int foodUsed = unitType.getFieldAsInteger(FOOD_USED, 0);
		final int foodMade = unitType.getFieldAsInteger(FOOD_MADE, 0);

		final float castBackswingPoint = unitType.getFieldAsFloat(CAST_BACKSWING_POINT, 0);
		final float castPoint = unitType.getFieldAsFloat(CAST_POINT, 0);

		final int pointValue = unitType.getFieldAsInteger(POINT_VALUE, 0);

		final int sightRadiusDay = unitType.getFieldAsInteger(SIGHT_RADIUS_DAY, 0);
		final int sightRadiusNight = unitType.getFieldAsInteger(SIGHT_RADIUS_NIGHT, 0);
		final boolean extendedLineOfSight = unitType.getFieldAsBoolean(EXTENDED_LOS, 0);

		final int goldBountyAwardedBase = unitType.getFieldAsInteger(GOLD_BOUNTY_AWARDED_BASE, 0);
		final int goldBountyAwardedDice = unitType.getFieldAsInteger(GOLD_BOUNTY_AWARDED_DICE, 0);
		final int goldBountyAwardedSides = unitType.getFieldAsInteger(GOLD_BOUNTY_AWARDED_SIDES, 0);

		final int lumberBountyAwardedBase = unitType.getFieldAsInteger(LUMBER_BOUNTY_AWARDED_BASE, 0);
		final int lumberBountyAwardedDice = unitType.getFieldAsInteger(LUMBER_BOUNTY_AWARDED_DICE, 0);
		final int lumberBountyAwardedSides = unitType.getFieldAsInteger(LUMBER_BOUNTY_AWARDED_SIDES, 0);

		final boolean revivesHeroes = unitType.getFieldAsBoolean(REVIVES_HEROES, 0);

		final List<War3ID> unitsTrained = inMapVersion(unitType.getFieldAsList(UNITS_TRAINED));
		final List<War3ID> unitsSold = inMapVersion(unitType.getFieldAsList(UNITS_SOLD));

		final List<War3ID> upgradesTo = inMapVersion(unitType.getFieldAsList(UPGRADES_TO));

		final List<War3ID> researchesAvailable = inMapVersion(unitType.getFieldAsList(RESEARCHES_AVAILABLE));

		final List<War3ID> dependencyOr = parseIDList(unitType.getFieldAsList(DEPENDENCY_EQUIVALENTS));

		final List<War3ID> upgradesUsed = parseIDList(unitType.getFieldAsList(UPGRADES_USED));
		final EnumMap<CUpgradeClass, War3ID> upgradeClassToType = new EnumMap<>(CUpgradeClass.class);
		for (final War3ID upgradeUsed : upgradesUsed) {
			final CUpgradeType upgradeType = this.upgradeData.getType(upgradeUsed);
			if (upgradeType != null) {
				final CUpgradeClass upgradeClass = upgradeType.getUpgradeClass();
				if (upgradeClass != null) {
					upgradeClassToType.put(upgradeClass, upgradeUsed);
				}
			}
		}

		final List<War3ID> structuresBuilt = inMapVersion(unitType.getFieldAsList(STRUCTURES_BUILT));

		final List<War3ID> itemsSold = inMapVersion(unitType.getFieldAsList(ITEMS_SOLD));
		final List<War3ID> itemsMade = inMapVersion(unitType.getFieldAsList(ITEMS_MADE));

		final War3ID defaultAutocastAbilityId;
		if ((defaultAutocastAbility != null) && (defaultAutocastAbility.trim().length() == 4)) {
			defaultAutocastAbilityId = War3ID.fromString(defaultAutocastAbility.trim());
		}
		else {
			defaultAutocastAbilityId = null;
		}
		final List<War3ID> heroAbilityList = parseIDList(heroAbilityListString);
		final List<War3ID> abilityList = parseIDList(abilityListString);

		final List<String> requirementsString = unitType.getFieldAsList(REQUIRES);
		final List<String> requirementsLevelsString = unitType.getFieldAsList(REQUIRES_AMOUNT);
		final List<CUnitTypeRequirement> requirements = parseRequirements(requirementsString,
				requirementsLevelsString);
		final int requirementsTiersCount = Math.min(REQUIRES_TIER_X.length,
				unitType.getFieldAsInteger(REQUIRES_TIER_COUNT, 0));
		final List<List<CUnitTypeRequirement>> requirementTiers = new ArrayList<>();
		for (int i = 1; i <= requirementsTiersCount; i++) {
			final List<String> requirementsTierString = unitType.getFieldAsList(REQUIRES_TIER_X[i - 1]);
			final List<CUnitTypeRequirement> tierRequirements = parseRequirements(requirementsTierString,
					Collections.emptyList());
			requirementTiers.add(tierRequirements);
		}

		final EnumSet<CBuildingPathingType> preventedPathingTypes = CBuildingPathingType
				.parsePathingTypeListSet(unitType.getFieldAsList(PREVENT_PLACE));
		final EnumSet<CBuildingPathingType> requiredPathingTypes = CBuildingPathingType
				.parsePathingTypeListSet(unitType.getFieldAsList(REQUIRE_PLACE));

		final String raceString = unitType.getFieldAsString(UNIT_RACE, 0);
		final CUnitRace unitRace = CUnitRace.parseRace(raceString);

		final boolean hero = Character.isUpperCase(typeId.charAt(0));

		final List<String> heroProperNames = Arrays.asList(properNames.split(","));

		final boolean neutralBuildingShowMinimapIcon = unitType.getFieldAsBoolean(NEUTRAL_BUILDING_SHOW_ICON, 0);

		final String tilesets = unitType.getField(TILESETS);
		final boolean special = unitType.getFieldAsBoolean(SPECIAL, 0);

		final CUnitType unitTypeInstance = new CUnitType(unitName, legacyName, typeId, life, lifeRegen, manaRegen, lifeRegenType,
				manaInitial, manaMaximum, speed, maxSpeed, minSpeed, defense, defaultAutocastAbilityId, abilityList,
				isBldg, movementType, moveHeight, collisionSize, classifications, attacks, attacksEnabled,
				armorType, raise, decay, defenseType, impactZ, buildingPathingPixelMap, deathTime, targetedAs,
				acquisitionRange, minimumAttackRange, structuresBuilt, unitsTrained, unitsSold, researchesAvailable,
				upgradesUsed, dependencyOr, upgradeClassToType, upgradesTo, itemsSold, itemsMade, unitRace,
				goldCost, lumberCost, foodUsed, foodMade, buildTime, goldRepairCost, lumberRepairCost, repairTime,
				preventedPathingTypes, requiredPathingTypes, propWindow, turnRate, requirements, requirementTiers,
				unitLevel, hero, strength, strPlus, agility, agiPlus, intelligence, intPlus, primaryAttribute,
				heroAbilityList, heroProperNames, properNamesCount, canFlee, priority, revivesHeroes, pointValue,
				castBackswingPoint, castPoint, canBeBuiltOnThem, canBuildOnMe, defenseUpgradeBonus, sightRadiusDay,
				sightRadiusNight, extendedLineOfSight, goldBountyAwardedBase, goldBountyAwardedDice,
				goldBountyAwardedSides, lumberBountyAwardedBase, lumberBountyAwardedDice, lumberBountyAwardedSides,
				neutralBuildingShowMinimapIcon, tilesets, special);
		unitTypeInstance.setMoveFloor(moveFloor);
		unitTypeInstance.setCanSleep(unitType.getFieldAsBoolean(CAN_SLEEP, 0));
		unitTypeInstance.setHideOnMinimap(unitType.getFieldAsBoolean(HIDE_ON_MINIMAP, 0));
		unitTypeInstance.setSelectionCircleOnWater(unitType.getFieldAsBoolean(SELECTION_CIRCLE_ON_WATER, 0));
		unitTypeInstance.setHideHeroBar(unitType.getFieldAsBoolean(HIDE_HERO_BAR, 0));
		unitTypeInstance.setHideHeroMinimap(unitType.getFieldAsBoolean(HIDE_HERO_MINIMAP, 0));
		unitTypeInstance.setHideHeroDeathMsg(unitType.getFieldAsBoolean(HIDE_HERO_DEATH_MSG, 0));
		unitTypeInstance.setOrientationInterpolation(unitType.getFieldAsInteger(ORIENTATION_INTERPOLATION, 0));
		unitTypeInstance.setProjectileLaunch(unitType.getFieldAsFloat(PROJECTILE_LAUNCH_X, 0),
				unitType.getFieldAsFloat(PROJECTILE_LAUNCH_Y, 0));
		unitTypeInstance.setOccluderHeight(unitType.getFieldAsFloat(OCCLUDER_HEIGHT, 0));
		unitTypeInstance.setCargoSize(unitType.getFieldAsInteger(CARGO_SIZE, 0));
		unitTypeInstance.setStock(stockMaxOf(unitType),
				unitType.getFieldAsInteger(STOCK_REPLENISH_INTERVAL, 0),
				unitType.getFieldAsInteger(STOCK_START_DELAY, 0), unitType.getFieldAsInteger(STOCK_INITIAL, 0));
		applyTechEquivalents(unitTypeInstance);
		return unitTypeInstance;
	}

	public static List<CUnitAttack> getEnabledAttacks(final List<CUnitAttack> attacks, final int attacksEnabled) {
		final List<CUnitAttack> enabledAttacks = new ArrayList<>();
		if ((attacksEnabled & 0x1) != 0) {
			if (attacks.size() > 0) {
				enabledAttacks.add(attacks.get(0));
			}
		}
		if ((attacksEnabled & 0x2) != 0) {
			if (attacks.size() > 1) {
				enabledAttacks.add(attacks.get(1));
			}
		}
		return enabledAttacks;
	}

	public void setItemData(final CItemData itemData) {
		this.itemData = itemData;
	}

	private List<War3ID> inMapVersion(final List<String> ids) {
		final List<War3ID> available = parseIDList(ids);
		if (this.mapGameVersion < this.gameVersion) {
			available.removeIf(id -> WarsmashConstants.isOutOfMapVersion(this.unitData.get(id.asStringValue()), this.mapGameVersion)
					|| this.upgradeData.isOutOfMapVersion(id)
					|| ((this.itemData != null) && this.itemData.isOutOfMapVersion(id)));
		}
		return available;
	}

	public static List<War3ID> parseIDList(final List<String> structuresBuiltString) {
		final List<War3ID> structuresBuilt = new ArrayList<>();
		for (final String structuresBuiltStringItem : structuresBuiltString) {
			final String id = War3ID.listEntry(structuresBuiltStringItem);
			if (id.length() == 4) {
				structuresBuilt.add(War3ID.fromString(id));
			}
		}
		return structuresBuilt;
	}

	public static Set<War3ID> parseIDSet(final List<String> structuresBuiltString) {
		final Set<War3ID> structuresBuilt = new HashSet<>();
		for (final String structuresBuiltStringItem : structuresBuiltString) {
			final String id = War3ID.listEntry(structuresBuiltStringItem);
			if (id.length() == 4) {
				structuresBuilt.add(War3ID.fromString(id));
			}
		}
		return structuresBuilt;
	}

	public static List<CUnitTypeRequirement> parseRequirements(final List<String> requirementsString,
			final List<String> requirementsLevelsString) {
		final List<CUnitTypeRequirement> requirements = new ArrayList<>();
		for (int i = 0; i < requirementsString.size(); i++) {
			final String item = War3ID.listEntry(requirementsString.get(i));
			if (item.length() == 4) {
				int level;
				if (i < requirementsLevelsString.size()) {
					level = SafeParse.parseInt(requirementsLevelsString.get(i), 1);
				}
				else if (requirementsLevelsString.size() > 0) {
					final String requirementLevel = requirementsLevelsString.get(requirementsLevelsString.size() - 1);
					level = SafeParse.parseInt(requirementLevel, 1);
				}
				else {
					level = 1;
				}
				requirements.add(new CUnitTypeRequirement(War3ID.fromString(item), level));
			}
		}
		return requirements;
	}

	private String getLegacyName(final GameObject unitType) {
		return unitType.getLegacyName();
	}

	private static final class AttackKeys {
		private final String backswingPoint, damagePoint, areaFull, areaHalf, areaQuarter, areaTargets, attackType,
				cooldown, damageBase, factorHalf, factorQuarter, lossFactor, dice, sides, spillDist, spillRadius,
				upgradeAmount, targetCount, projectileArc, missileArt, homing, projectileSpeed, range, rangeBuffer,
				showUi, targetsAllowed, weaponSound, weaponType;

		private AttackKeys(final String... keys) {
			int i = 0;
			this.backswingPoint = keys[i++];
			this.damagePoint = keys[i++];
			this.areaFull = keys[i++];
			this.areaHalf = keys[i++];
			this.areaQuarter = keys[i++];
			this.areaTargets = keys[i++];
			this.attackType = keys[i++];
			this.cooldown = keys[i++];
			this.damageBase = keys[i++];
			this.factorHalf = keys[i++];
			this.factorQuarter = keys[i++];
			this.lossFactor = keys[i++];
			this.dice = keys[i++];
			this.sides = keys[i++];
			this.spillDist = keys[i++];
			this.spillRadius = keys[i++];
			this.upgradeAmount = keys[i++];
			this.targetCount = keys[i++];
			this.projectileArc = keys[i++];
			this.missileArt = keys[i++];
			this.homing = keys[i++];
			this.projectileSpeed = keys[i++];
			this.range = keys[i++];
			this.rangeBuffer = keys[i++];
			this.showUi = keys[i++];
			this.targetsAllowed = keys[i++];
			this.weaponSound = keys[i++];
			this.weaponType = keys[i++];
		}
	}

	private static final AttackKeys ATTACK_ONE_KEYS = new AttackKeys(ATTACK1_BACKSWING_POINT, ATTACK1_DAMAGE_POINT,
			ATTACK1_AREA_OF_EFFECT_FULL_DMG, ATTACK1_AREA_OF_EFFECT_HALF_DMG, ATTACK1_AREA_OF_EFFECT_QUARTER_DMG,
			ATTACK1_AREA_OF_EFFECT_TARGETS, ATTACK1_ATTACK_TYPE, ATTACK1_COOLDOWN, ATTACK1_DMG_BASE,
			ATTACK1_DAMAGE_FACTOR_HALF, ATTACK1_DAMAGE_FACTOR_QUARTER, ATTACK1_DAMAGE_LOSS_FACTOR, ATTACK1_DMG_DICE,
			ATTACK1_DMG_SIDES_PER_DIE, ATTACK1_DMG_SPILL_DIST, ATTACK1_DMG_SPILL_RADIUS, ATTACK1_DMG_UPGRADE_AMT,
			ATTACK1_TARGET_COUNT, ATTACK1_PROJECTILE_ARC, ATTACK1_MISSILE_ART, ATTACK1_PROJECTILE_HOMING_ENABLED,
			ATTACK1_PROJECTILE_SPEED, ATTACK1_RANGE, ATTACK1_RANGE_MOTION_BUFFER, ATTACK1_SHOW_UI,
			ATTACK1_TARGETS_ALLOWED, ATTACK1_WEAPON_SOUND, ATTACK1_WEAPON_TYPE);
	private static final AttackKeys ATTACK_TWO_KEYS = new AttackKeys(ATTACK2_BACKSWING_POINT, ATTACK2_DAMAGE_POINT,
			ATTACK2_AREA_OF_EFFECT_FULL_DMG, ATTACK2_AREA_OF_EFFECT_HALF_DMG, ATTACK2_AREA_OF_EFFECT_QUARTER_DMG,
			ATTACK2_AREA_OF_EFFECT_TARGETS, ATTACK2_ATTACK_TYPE, ATTACK2_COOLDOWN, ATTACK2_DMG_BASE,
			ATTACK2_DAMAGE_FACTOR_HALF, ATTACK2_DAMAGE_FACTOR_QUARTER, ATTACK2_DAMAGE_LOSS_FACTOR, ATTACK2_DMG_DICE,
			ATTACK2_DMG_SIDES_PER_DIE, ATTACK2_DMG_SPILL_DIST, ATTACK2_DMG_SPILL_RADIUS, ATTACK2_DMG_UPGRADE_AMT,
			ATTACK2_TARGET_COUNT, ATTACK2_PROJECTILE_ARC, ATTACK2_MISSILE_ART, ATTACK2_PROJECTILE_HOMING_ENABLED,
			ATTACK2_PROJECTILE_SPEED, ATTACK2_RANGE, ATTACK2_RANGE_MOTION_BUFFER, ATTACK2_SHOW_UI,
			ATTACK2_TARGETS_ALLOWED, ATTACK2_WEAPON_SOUND, ATTACK2_WEAPON_TYPE);

	/**
	 * The second attack takes the projectile of the first when it has none of its own, and is hidden from the UI when
	 * it only repeats the first against trees or structures.
	 */
	private CUnitAttack parseAttack(final GameObject unitType, final AttackKeys keys, final AttackKeys fallbackKeys,
			final List<CUnitAttack> previousAttacks, final EnumSet<SecondaryTag> attackIndex) {
		final float animationBackswingPoint = unitType.getFieldAsFloat(keys.backswingPoint, 0);
		final float animationDamagePoint = unitType.getFieldAsFloat(keys.damagePoint, 0);
		final int areaOfEffectFullDamage = unitType.getFieldAsInteger(keys.areaFull, 0);
		final int areaOfEffectMediumDamage = unitType.getFieldAsInteger(keys.areaHalf, 0);
		final int areaOfEffectSmallDamage = unitType.getFieldAsInteger(keys.areaQuarter, 0);
		final EnumSet<CTargetType> areaOfEffectTargets = CTargetType
				.parseTargetTypeSet(unitType.getFieldAsList(keys.areaTargets));
		final CAttackType attackType = CAttackType.parseAttackType(unitType.getFieldAsString(keys.attackType, 0));
		final float cooldownTime = unitType.getFieldAsFloat(keys.cooldown, 0);
		final int damageBase = unitType.getFieldAsInteger(keys.damageBase, 0);
		final float damageFactorMedium = unitType.getFieldAsFloat(keys.factorHalf, 0);
		final float damageFactorSmall = unitType.getFieldAsFloat(keys.factorQuarter, 0);
		final float damageLossFactor = unitType.getFieldAsFloat(keys.lossFactor, 0);
		final int damageDice = unitType.getFieldAsInteger(keys.dice, 0);
		final int damageSidesPerDie = unitType.getFieldAsInteger(keys.sides, 0);
		final float damageSpillDistance = unitType.getFieldAsFloat(keys.spillDist, 0);
		final float damageSpillRadius = unitType.getFieldAsFloat(keys.spillRadius, 0);
		final int damageUpgradeAmount = unitType.getFieldAsInteger(keys.upgradeAmount, 0);
		final int maximumNumberOfTargets = unitType.getFieldAsInteger(keys.targetCount, 0);
		// The missile fields are lists: the first value is the first attack's, the second the second one's.
		final boolean second = fallbackKeys != null;
		final int artIndex = second ? missileIndex(unitType, keys.missileArt) : 0;
		final String projectileArt = unitType.getFieldAsString(keys.missileArt, artIndex);
		final float projectileArc = unitType.getFieldAsFloat(keys.projectileArc,
				second ? missileIndex(unitType, keys.projectileArc) : 0);
		int projectileSpeed = unitType.getFieldAsInteger(keys.projectileSpeed,
				second ? missileIndex(unitType, keys.projectileSpeed) : 0);
		if (second && (artIndex == 0) && (projectileSpeed <= 0)) {
			projectileSpeed = unitType.getFieldAsInteger(keys.projectileSpeed, 0);
		}
		final boolean projectileHomingEnabled = unitType.getFieldAsBoolean(keys.homing,
				second ? missileIndex(unitType, keys.homing) : 0);
		final int range = unitType.getFieldAsInteger(keys.range, 0);
		final float rangeMotionBuffer = unitType.getFieldAsFloat(keys.rangeBuffer, 0);
		boolean showUI = unitType.getFieldAsBoolean(keys.showUi, 0);
		final EnumSet<CTargetType> targetsAllowed = CTargetType
				.parseTargetTypeSet(unitType.getFieldAsList(keys.targetsAllowed));
		final String weaponSound = unitType.getFieldAsString(keys.weaponSound, 0);
		final String weaponTypeName = unitType.getFieldAsString(keys.weaponType, 0);
		CWeaponType weaponType = CWeaponType.NONE;
		if (!"_".equals(weaponTypeName) && !weaponTypeName.isEmpty()) {
			weaponType = CWeaponType.parseWeaponType(weaponTypeName);
		}
		if ((fallbackKeys != null) && !previousAttacks.isEmpty()) {
			final CUnitAttack otherAttack = previousAttacks.get(0);
			if ((otherAttack.getAttackType() == attackType) && (targetsAllowed.size() == 1)
					&& (targetsAllowed.contains(CTargetType.TREE)
							|| (targetsAllowed.contains(CTargetType.STRUCTURE)
									&& (otherAttack.getDamageBase() == damageBase)
									&& (otherAttack.getDamageSidesPerDie() == damageSidesPerDie)
									&& (otherAttack.getDamageDice() == damageDice)))) {
				showUI = false;
			}
		}
		return createAttack(animationBackswingPoint, animationDamagePoint, areaOfEffectFullDamage,
				areaOfEffectMediumDamage, areaOfEffectSmallDamage, areaOfEffectTargets, attackType, cooldownTime,
				damageBase, damageFactorMedium, damageFactorSmall, damageLossFactor, damageDice, damageSidesPerDie,
				damageSpillDistance, damageSpillRadius, damageUpgradeAmount, maximumNumberOfTargets, projectileArc,
				projectileArt, projectileHomingEnabled, projectileSpeed, range, rangeMotionBuffer, showUI,
				targetsAllowed, weaponSound, weaponType, attackIndex);
	}

	/** Where the second attack's value of a missile field is: a unit without one uses the first attack's. */
	private static int missileIndex(final GameObject unitType, final String field) {
		final List<String> values = unitType.getFieldAsList(field);
		if ((values == null) || (values.size() < 2)) {
			return 0;
		}
		final String value = values.get(1).trim();
		return value.isEmpty() || "_".equals(value) || "-".equals(value) ? 0 : 1;
	}

	private CUnitAttack createAttack(final float animationBackswingPoint, final float animationDamagePoint,
			final int areaOfEffectFullDamage, final int areaOfEffectMediumDamage, final int areaOfEffectSmallDamage,
			final EnumSet<CTargetType> areaOfEffectTargets, final CAttackType attackType, final float cooldownTime,
			final int damageBase, final float damageFactorMedium, final float damageFactorSmall,
			final float damageLossFactor, final int damageDice, final int damageSidesPerDie,
			final float damageSpillDistance, final float damageSpillRadius, final int damageUpgradeAmount,
			final int maximumNumberOfTargets, final float projectileArc, final String projectileArt,
			final boolean projectileHomingEnabled, final int projectileSpeed, final int range,
			final float rangeMotionBuffer, final boolean showUI, final EnumSet<CTargetType> targetsAllowed,
			final String weaponSound, final CWeaponType weaponType, final EnumSet<SecondaryTag> animationTags) {
		final CUnitAttack attack;
		switch (weaponType) {
		case MISSILE:
			attack = new CUnitAttackMissile(animationBackswingPoint, animationDamagePoint, attackType, cooldownTime,
					damageBase, damageDice, damageSidesPerDie, damageUpgradeAmount, range, rangeMotionBuffer, showUI,
					targetsAllowed, weaponSound, weaponType, animationTags, projectileArc, projectileArt,
					projectileHomingEnabled, projectileSpeed);
			break;
		case MBOUNCE:
			attack = new CUnitAttackMissileBounce(animationBackswingPoint, animationDamagePoint, attackType,
					cooldownTime, damageBase, damageDice, damageSidesPerDie, damageUpgradeAmount, range,
					rangeMotionBuffer, showUI, targetsAllowed, weaponSound, weaponType, animationTags, projectileArc,
					projectileArt, projectileHomingEnabled, projectileSpeed, damageLossFactor, maximumNumberOfTargets,
					areaOfEffectFullDamage, areaOfEffectTargets);
			break;
		case MSPLASH:
		case ARTILLERY:
			attack = new CUnitAttackMissileSplash(animationBackswingPoint, animationDamagePoint, attackType,
					cooldownTime, damageBase, damageDice, damageSidesPerDie, damageUpgradeAmount, range,
					rangeMotionBuffer, showUI, targetsAllowed, weaponSound, weaponType, animationTags, projectileArc,
					projectileArt, projectileHomingEnabled, projectileSpeed, areaOfEffectFullDamage,
					areaOfEffectMediumDamage, areaOfEffectSmallDamage, areaOfEffectTargets, damageFactorMedium,
					damageFactorSmall, weaponType == CWeaponType.ARTILLERY);
			break;
		case MLINE:
		case ALINE:
			attack = new CUnitAttackMissileLine(animationBackswingPoint, animationDamagePoint, attackType, cooldownTime,
					damageBase, damageDice, damageSidesPerDie, damageUpgradeAmount, range, rangeMotionBuffer, showUI,
					targetsAllowed, weaponSound, weaponType, animationTags, projectileArc, projectileArt,
					projectileHomingEnabled, projectileSpeed, damageSpillDistance, damageSpillRadius,
					weaponType == CWeaponType.ALINE);
			((CUnitAttackMissileLine) attack).setSpill(damageLossFactor, areaOfEffectTargets);
			break;
		case INSTANT:
			attack = new CUnitAttackInstant(animationBackswingPoint, animationDamagePoint, attackType, cooldownTime,
					damageBase, damageDice, damageSidesPerDie, damageUpgradeAmount, range, rangeMotionBuffer, showUI,
					targetsAllowed, weaponSound, weaponType, animationTags, projectileArt);
			break;
		default:
		case NORMAL:
			attack = new CUnitAttackNormal(animationBackswingPoint, animationDamagePoint, attackType, cooldownTime,
					damageBase, damageDice, damageSidesPerDie, damageUpgradeAmount, range, rangeMotionBuffer, showUI,
					targetsAllowed, weaponSound, weaponType, animationTags);
			break;
		}
		return attack;
	}

	public int getFormationRank(final War3ID unitTypeId) {
		final GameObject unitType = this.unitData.get(unitTypeId.asStringValue());
		return unitType == null ? 0 : unitType.getFieldAsInteger("formation", 0);
	}

	public float getTurnRate(final War3ID unitTypeId) {
		return this.unitData.get(unitTypeId.asStringValue()).getFieldAsFloat(TURN_RATE, 0);
	}

	/**
	 * Image pool numbers the shadow of a living unit of this type takes, measured on 1.29: two for a unit with a shadow
	 * that is not a building, none for a building.
	 */
	public int getShadowImageCount(final War3ID unitTypeId) {
		final GameObject unitType = this.unitData.get(unitTypeId.asStringValue());
		if ((unitType == null) || unitType.getFieldAsBoolean(IS_BLDG, 0)
				|| !isArtSet(unitType.getFieldAsString(UNIT_SHADOW, 0))) {
			return 0;
		}
		return 2;
	}

	/** A ground texture takes one image and one ubersplat pool number, like a script ubersplat (measured on 1.29). */

	public boolean hasUberSplat(final War3ID unitTypeId) {
		final GameObject unitType = this.unitData.get(unitTypeId.asStringValue());
		return (unitType != null) && isArtSet(unitType.getFieldAsString(UBER_SPLAT, 0));
	}

	private static boolean isArtSet(final String value) {
		return (value != null) && !value.isEmpty() && !"_".equals(value);
	}

	public boolean isBuilding(final War3ID unitTypeId) {
		return this.unitData.get(unitTypeId.asStringValue()).getFieldAsBoolean(IS_BLDG, 0);
	}

	public String getName(final War3ID unitTypeId) {
		return this.unitData.get(unitTypeId.asStringValue()).getName();
	}

	/**
	 * The race as the data names it; CUnitRace folds races such as "commoner" into OTHER.
	 */
	public String getRaceName(final War3ID unitTypeId) {
		final GameObject unitType = this.unitData.get(unitTypeId.asStringValue());
		return unitType == null ? "" : unitType.getFieldAsString(UNIT_RACE, 0);
	}

	public int getDefense(final War3ID unitTypeId) {
		return this.unitData.get(unitTypeId.asStringValue()).getFieldAsInteger(DEFENSE, 0);
	}

	/** The row of the type in the unit data, or null when they have none. */
	public GameObject getTypeData(final War3ID unitTypeId) {
		return this.unitData.get(unitTypeId.asStringValue());
	}

	public float getProjectileLaunchX(final War3ID unitTypeId) {
		final CUnitType made = this.unitIdToUnitType.get(unitTypeId);
		if (made != null) {
			return made.getProjectileLaunchX();
		}
		return this.unitData.get(unitTypeId.asStringValue()).getFieldAsFloat(PROJECTILE_LAUNCH_X, 0);
	}

	public float getProjectileLaunchY(final War3ID unitTypeId) {
		final CUnitType made = this.unitIdToUnitType.get(unitTypeId);
		if (made != null) {
			return made.getProjectileLaunchY();
		}
		return this.unitData.get(unitTypeId.asStringValue()).getFieldAsFloat(PROJECTILE_LAUNCH_Y, 0);
	}

	public float getProjectileLaunchZ(final War3ID unitTypeId) {
		return this.unitData.get(unitTypeId.asStringValue()).getFieldAsFloat(PROJECTILE_LAUNCH_Z, 0);
	}

	/** The height the unit's missiles start at where it is: one that swims has a height of its own for it. */
	public float getProjectileLaunchZ(final CSimulation simulation, final CUnit unit) {
		return isSwimming(simulation, unit)
				? this.unitData.get(unit.getTypeId().asStringValue()).getFieldAsFloat(PROJECTILE_LAUNCH_SWIM_Z, 0)
				: getProjectileLaunchZ(unit.getTypeId());
	}

	/** The height missiles hit the widget at where it is. */
	public float getProjectileImpactZ(final CSimulation simulation, final CWidget widget) {
		return (widget instanceof CUnit) && isSwimming(simulation, (CUnit) widget)
				? this.unitData.get(((CUnit) widget).getTypeId().asStringValue())
						.getFieldAsFloat(PROJECTILE_IMPACT_SWIM_Z, 0)
				: widget.getImpactZ();
	}

	/** Whether a unit that both walks and swims is in water too deep to walk in. */
	private static boolean isSwimming(final CSimulation simulation, final CUnit unit) {
		if (unit.getUnitType().getMovementType() != MovementType.AMPHIBIOUS) {
			return false;
		}
		final PathingGrid pathingGrid = simulation.getPathingGrid();
		return pathingGrid.isPathable(unit.getX(), unit.getY(), PathingGrid.PathingType.SWIMMABLE)
				&& !pathingGrid.isPathable(unit.getX(), unit.getY(), PathingGrid.PathingType.WALKABLE);
	}

	/**
	 * Tech equivalents such as TALT or TWN2 are profile entries listing the units that count as them; a unit type
	 * unlocks each equivalent that names it, as if it were one of its own DependencyOr entries.
	 */
	public void setTechEquivalents(final Map<War3ID, List<War3ID>> techEquivalentToUnitIds) {
		this.unitIdToTechEquivalents.clear();
		for (final Map.Entry<War3ID, List<War3ID>> entry : techEquivalentToUnitIds.entrySet()) {
			for (final War3ID unitId : entry.getValue()) {
				List<War3ID> equivalents = this.unitIdToTechEquivalents.get(unitId);
				if (equivalents == null) {
					equivalents = new ArrayList<>();
					this.unitIdToTechEquivalents.put(unitId, equivalents);
				}
				equivalents.add(entry.getKey());
			}
		}
	}

	public void setTechEquivalentNames(final Map<War3ID, String> techEquivalentNames) {
		this.techEquivalentNames = techEquivalentNames;
	}

	/** The name a requirement for a tech equivalent is shown with, or null when the data has none. */
	public String getTechEquivalentName(final War3ID techEquivalent) {
		return this.techEquivalentNames.get(techEquivalent);
	}

	private void applyTechEquivalents(final CUnitType unitType) {
		final List<War3ID> equivalents = this.unitIdToTechEquivalents.get(unitType.getTypeId());
		if (equivalents != null) {
			for (final War3ID equivalent : equivalents) {
				if (!unitType.getDependencyOr().contains(equivalent)) {
					unitType.getDependencyOr().add(equivalent);
				}
			}
		}
	}

	/**
	 * The vertex color {r, g, b, a} units of the type are drawn with until something changes it: the type's tinting
	 * color, opaque. White for a type the data does not have. The color every player has: a graphics package can draw
	 * the type in another one.
	 */
	public float[] getTintingColor(final War3ID rawcode) {
		final GameObject loaded = this.unitData.get(rawcode.asStringValue());
		if (loaded == null) {
			return new float[] { 1, 1, 1, 1 };
		}
		final GameObject unitType = loaded.getClassic();
		return new float[] { unitType.getFieldAsInteger(TINT_RED, 0) / 255f,
				unitType.getFieldAsInteger(TINT_GREEN, 0) / 255f, unitType.getFieldAsInteger(TINT_BLUE, 0) / 255f, 1 };
	}

	public CUnitType getUnitType(final War3ID rawcode) {
		final CUnitType unitTypeInstance = this.unitIdToUnitType.get(rawcode);
		if (unitTypeInstance != null) {
			return unitTypeInstance;
		}
		final GameObject unitType = this.unitData.get(rawcode.asStringValue());
		if ((unitType == null) || WarsmashConstants.isOutOfMapVersion(unitType, this.mapGameVersion)) {
			return null;
		}
		final ArgbImage buildingPathingPixelMap = this.pathingTextures
				.getFootprint(unitType.getFieldAsString(PATHING_TEXTURE, 0));
		return getUnitTypeInstance(rawcode, buildingPathingPixelMap, unitType);
	}

	/**
	 * The stock a shop starts a sold unit type with, {maximum, replenish interval, start delay, initial}, read from
	 * the data without making the whole unit type: a shop only needs these when it is made, and the type is made when
	 * something else asks for it. Null for a type the game does not have.
	 */
	/** Measured on 1.29: a sold unit whose data leaves the maximum stock blank has a stock of one. */
	private static int stockMaxOf(final GameObject unitType) {
		return Math.max(1, unitType.getFieldAsInteger(STOCK_MAX, 0));
	}

	public int[] getStockData(final War3ID rawcode) {
		final CUnitType made = this.unitIdToUnitType.get(rawcode);
		if (made != null) {
			return new int[] { made.getStockMax(), made.getStockReplenishInterval(), made.getStockStartDelay(),
					made.getStockInitial() };
		}
		int[] stock = this.unitIdToStockData.get(rawcode);
		if (stock == null) {
			final GameObject unitType = this.unitData.get(rawcode.asStringValue());
			if ((unitType == null) || WarsmashConstants.isOutOfMapVersion(unitType, this.mapGameVersion)) {
				return null;
			}
			stock = new int[] { stockMaxOf(unitType),
					unitType.getFieldAsInteger(STOCK_REPLENISH_INTERVAL, 0),
					unitType.getFieldAsInteger(STOCK_START_DELAY, 0), unitType.getFieldAsInteger(STOCK_INITIAL, 0) };
			this.unitIdToStockData.put(rawcode, stock);
		}
		return stock.clone();
	}

	/**
	 * The unit type a script names by its legacy name. Where types share a name it is the last of them in the order of
	 * the data, whichever types were made before: a computer makes types for what its own player looks at, and the
	 * answer has to be the same on every computer. A name no type has as written takes the first type that has it in
	 * other letters, upper or lower case.
	 */
	public CUnitType getUnitTypeByJassLegacyName(final String jassLegacyName) {
		if (jassLegacyName == null) {
			return null;
		}
		if (this.jassLegacyNameToUnitId == null) {
			readJassLegacyNames();
		}
		War3ID typeId = this.jassLegacyNameToUnitId.get(jassLegacyName);
		if (typeId == null) {
			typeId = this.jassLegacyNameToUnitIdAnyCase.get(jassLegacyName);
		}
		return typeId == null ? null : getUnitType(typeId);
	}

	private void readJassLegacyNames() {
		this.jassLegacyNameToUnitId = new HashMap<>();
		this.jassLegacyNameToUnitIdAnyCase = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
		for (final String key : this.unitData.keySet()) {
			final GameObject unitType = this.unitData.get(key);
			final String legacyName = getLegacyName(unitType);
			if (legacyName == null) {
				continue;
			}
			final War3ID typeId = War3ID.fromString(key);
			this.jassLegacyNameToUnitIdAnyCase.putIfAbsent(legacyName, typeId);
			if (!WarsmashConstants.isOutOfMapVersion(unitType, this.mapGameVersion)) {
				this.jassLegacyNameToUnitId.put(legacyName, typeId);
			}
		}
	}

	private CUnitType getUnitTypeInstanceLightweight(final War3ID typeId, final GameObject unitType) {
		CUnitType unitTypeInstance = this.unitIdToUnitType.get(typeId);
		if (unitTypeInstance == null) {
			unitTypeInstance = parseUnitType(typeId, null, unitType);
			this.unitIdToUnitTypeLightweight.put(typeId, unitTypeInstance);
		}
		return unitTypeInstance;
	}

	public CUnitType getUnitTypeLightweight(final War3ID rawcode) {
		final CUnitType unitTypeInstance = this.unitIdToUnitType.get(rawcode);
		if (unitTypeInstance != null) {
			return unitTypeInstance;
		}
		final GameObject unitType = this.unitData.get(rawcode.asStringValue());
		if ((unitType == null) || WarsmashConstants.isOutOfMapVersion(unitType, this.mapGameVersion)) {
			return null;
		}
		return getUnitTypeInstanceLightweight(rawcode, unitType);
	}

	/**
	 * ChooseRandomCreep: a creep from the hostile palette (not special, not campaign, not a building) of the level,
	 * or of any level for a negative level.
	 */
	public War3ID chooseRandomCreep(final int level, final Random random) {
		final List<War3ID> choices = new ArrayList<>();
		for (final String key : this.unitData.keySet()) {
			final GameObject unitType = this.unitData.get(key);
			if ((unitType != null) && unitType.getFieldAsBoolean("hostilePal", 0)
					&& !unitType.getFieldAsBoolean("special", 0) && !unitType.getFieldAsBoolean("campaign", 0)
					&& !unitType.getFieldAsBoolean(IS_BLDG, 0)
					&& ((level < 0) || (unitType.getFieldAsInteger(UNIT_LEVEL, 0) == level))) {
				choices.add(War3ID.fromString(key));
			}
		}
		return choices.isEmpty() ? null : choices.get(random.nextInt(choices.size()));
	}

	/**
	 * ChooseRandomNPBuilding: a neutral building marked as usable for random placement (nbrandom).
	 */
	public War3ID chooseRandomNPBuilding(final Random random) {
		final List<War3ID> choices = new ArrayList<>();
		for (final String key : this.unitData.keySet()) {
			final GameObject unitType = this.unitData.get(key);
			if ((unitType != null) && unitType.getFieldAsBoolean("nbrandom", 0)) {
				choices.add(War3ID.fromString(key));
			}
		}
		return choices.isEmpty() ? null : choices.get(random.nextInt(choices.size()));
	}

	/**
	 * {@link #getAllUnitTypesLightweight()} for the types it has not made yet, a slice of time at a time, so that the
	 * loading screen keeps being drawn; the types are made in the same order.
	 *
	 * @return whether every type is made
	 */
	public boolean scanUnitTypesLightweightFor(final long nanos) {
		final Set<String> keys = this.unitData.keySet();
		if ((this.lightweightScannedKeyCount == keys.size()) || (this.unitIdToUnitTypeLightweight.size() >= keys.size())) {
			finishLightweightScan(keys);
			return true;
		}
		if (this.lightweightScan == null) {
			this.lightweightScan = keys.iterator();
		}
		final long end = System.nanoTime() + nanos;
		while (this.lightweightScan.hasNext()) {
			getUnitTypeLightweight(War3ID.fromString(this.lightweightScan.next()));
			if (System.nanoTime() >= end) {
				return false;
			}
		}
		finishLightweightScan(keys);
		return true;
	}

	public Collection<CUnitType> getAllUnitTypesLightweight() {
		final Set<String> keys = this.unitData.keySet();
		// Keys the map version hides never get a type, so the count of types stays below the count of keys and every
		// call would parse the keys again; the keys are walked once for each size they have.
		if (this.lightweightScannedKeyCount != keys.size()) {
			for (final String key : keys) {
				this.getUnitTypeLightweight(War3ID.fromString(key));
			}
			finishLightweightScan(keys);
		}
		return this.unitIdToUnitTypeLightweight.values();
	}

	/**
	 * Puts the types in the order they have when nothing made one before the scan: random choices are taken from their
	 * order, and what was made before depends on what the player of this computer looked at.
	 */
	private void finishLightweightScan(final Set<String> keys) {
		final Map<War3ID, CUnitType> made = new HashMap<>(this.unitIdToUnitTypeLightweight);
		this.unitIdToUnitTypeLightweight = new HashMap<>();
		for (final String key : keys) {
			final War3ID typeId = War3ID.fromString(key);
			final CUnitType unitType = made.get(typeId);
			if (unitType != null) {
				this.unitIdToUnitTypeLightweight.put(typeId, unitType);
			}
		}
		this.lightweightScan = null;
		this.lightweightScannedKeyCount = keys.size();
	}

	/**
	 * Every type that upgrades into the given one, directly or through a chain: a Castle yields Keep and Town Hall.
	 */
	public List<War3ID> getUpgradedFromTypeIds(final War3ID typeId) {
		if (this.unitIdToUpgradedFrom == null) {
			final Map<War3ID, List<War3ID>> directSources = new HashMap<>();
			for (final CUnitType type : new ArrayList<>(getAllUnitTypesLightweight())) {
				for (final War3ID upgradeTarget : type.getUpgradesTo()) {
					directSources.computeIfAbsent(upgradeTarget, (key) -> new ArrayList<>()).add(type.getTypeId());
				}
			}
			final Map<War3ID, List<War3ID>> allSources = new HashMap<>();
			for (final War3ID target : directSources.keySet()) {
				final Set<War3ID> visited = new HashSet<>();
				visited.add(target);
				final List<War3ID> sources = new ArrayList<>();
				final List<War3ID> open = new ArrayList<>(directSources.get(target));
				while (!open.isEmpty()) {
					final War3ID source = open.remove(open.size() - 1);
					if (visited.add(source)) {
						sources.add(source);
						final List<War3ID> further = directSources.get(source);
						if (further != null) {
							open.addAll(further);
						}
					}
				}
				allSources.put(target, sources);
			}
			this.unitIdToUpgradedFrom = allSources;
		}
		final List<War3ID> sources = this.unitIdToUpgradedFrom.get(typeId);
		return sources == null ? Collections.<War3ID>emptyList() : sources;
	}
}
