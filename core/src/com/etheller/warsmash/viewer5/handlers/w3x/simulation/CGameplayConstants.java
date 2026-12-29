package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.util.Arrays;

import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABDataText;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;

/**
 * Stores some gameplay constants at runtime in a java object (symbol table) to
 * maybe be faster than a map.
 */
public class CGameplayConstants {
	private final float attackHalfAngle;
	private final float[][] damageBonusTable;
	private final float maxCollisionRadius;
	private final float decayTime;
	private final float callForHelp;
	private final float creepCallForHelp;
	private final float aiCallForHelp;
	private final float guardDistance;
	private final float maxGuardDistance;
	private final float guardReturnTime;
	private final float boneDecayTime;
	private final float dissipateTime;
	private final float bulletDeathTime;
	private final float closeEnoughRange;
	private final float dawnTimeGameHours;
	private final float duskTimeGameHours;
	private final float gameDayHours;
	private final float gameDayLength;
	private final float structureDecayTime;
	private final float buildingAngle;
	private final float rootAngle;

	private final float fogFlashTime;
	private final float dyingRevealRadius;
	private final float foggedAttackRevealRadius;

	private final float defenseArmor;
	
	private final boolean canDisableDivineShield;

	private final float[] etherealDamageBonus;
	private final boolean etherealDamageBonusAlly;
	
	private final float frostAttackSpeedDecrease;
	private final float frostMoveSpeedDecrease;

	private final boolean allowMultiBounce;
	private final boolean abolishMagicSmartDispel;
	private final boolean invulnerableSummonsTakeDispelDamage;
	private final boolean magicImmuneResistsDamage;
	private final boolean magicImmuneResistsLeech;
	private final boolean magicImmuneResistsThorns;
	private final boolean magicImmuneResistsUltimates;

	private final boolean defendDeflection;

	private final int heroMaxReviveCostGold;
	private final int heroMaxReviveCostLumber;
	private final int heroMaxReviveTime;
	private final float constructionRefundRate;
	private final int foodCeiling;
	private final float upgradeRefundRate;
	private final float researchRefundRate;
	private final float trainRefundRate;
	private final float reviveRefundRate;
	private final boolean upgradeDamageRefundPenalty;
	private final boolean constructionDamageRefundPenalty;
	private final boolean ensnareIsMagic;
	private final boolean webIsMagic;
	private final boolean displayEnemyInventory;
	private final boolean displayBuildingStatus;
	private final boolean itemStackingEnabled;
	private final boolean illusionsBestowAuras;
	private final float unitSaleAggroRange;
	private final boolean morphLandClosest;
	private final boolean morphAlternateDisable;
	private final float itemSaleAggroRange;
	private final float abilSaleAggroRange;
	private final boolean drainTransfersLife;
	private final boolean drainTransfersMana;
	private final boolean drainGivesBonusLife;
	private final boolean drainGivesBonusMana;
	private final int tradingIncSmall;
	private final int tradingIncLarge;
	private final boolean illusionsCanRestoreLife;
	private final boolean illusionsCanRestoreMana;
	private final boolean illusionsGetMoveSpeedBonus;
	private final boolean illusionsGetDefenseBonus;
	private final boolean moveSpeedBonusesStack;
	private final boolean animatedUnitsBestowAuras;
	private final boolean invisibleUnitsBestowAuras;
	private final boolean burrowedUnitsBestowAuras;
	private final boolean polymorphedUnitsBestowAuras;
	private final boolean illusionsGetAutocast;
	private final boolean cycloneStasis;
	private final boolean depCheckAlias;
	private final float etherealHealBonus;
	private final float reactionDelay;
	private final boolean massTeleportCluster;

	private final int heroMaxAwakenCostGold;
	private final int heroMaxAwakenCostLumber;

	private final float heroReviveManaStart;
	private final float heroReviveManaFactor;
	private final float heroReviveLifeFactor;
	private final float heroAwakenManaStart;
	private final float heroAwakenManaFactor;
	private final float heroAwakenLifeFactor;

	private final int heroExpRange;

	private final float reviveBaseFactor;
	private final float reviveLevelFactor;
	private final float reviveBaseLumberFactor;
	private final float reviveLumberLevelFactor;
	private final float reviveMaxFactor;
	private final float reviveTimeFactor;
	private final float reviveMaxTimeFactor;

	private final float awakenBaseFactor;
	private final float awakenLevelFactor;
	private final float awakenBaseLumberFactor;
	private final float awakenLumberLevelFactor;
	private final float awakenMaxFactor;

	private final int maxHeroLevel;
	private final int maxUnitLevel;
	private final int[] needHeroXp;
	private final int[] needHeroXpSum;
	private final int[] grantHeroXp;
	private final int[] grantNormalXp;
	private final int[] heroFactorXp;
	private final float summonedKillFactor;
	private final float strAttackBonus;
	private final float strHitPointBonus;
	private final float strRegenBonus;
	private final float intManaBonus;
	private final float intRegenBonus;
	private final float agiDefenseBonus;
	private final float agiDefenseBase;
	private final float agiMoveBonus;
	private final float agiAttackSpeedBonus;

	private final float needHeroXPFormulaA;
	private final float needHeroXPFormulaB;
	private final float needHeroXPFormulaC;
	private final int grantHeroXPFormulaA;
	private final int grantHeroXPFormulaB;
	private final int grantHeroXPFormulaC;
	private final int grantNormalXPFormulaA;
	private final int grantNormalXPFormulaB;
	private final int grantNormalXPFormulaC;

	private final int heroAbilityLevelSkip;

	private final boolean globalExperience;
	private final boolean maxLevelHeroesDrainExp;
	private final boolean buildingKillsGiveExp;

	private final float dropItemRange;
	private final float giveItemRange;
	private final float pickupItemRange;
	private final float pawnItemRange;
	private final float pawnItemRate;
	private final float neutralBuildingPollPeriod;

	private final float followRange;
	private final float structureFollowRange;
	private final float followItemRange;
	private final float spellCastRangeBuffer;

	private final boolean relativeUpgradeCosts;
	private final float minUnitSpeed;
	private final float maxUnitSpeed;
	private final float minBldgSpeed;
	private final float maxBldgSpeed;

	private final float chanceToMiss;
	private final int[] upkeepUsage;
	private final float[] upkeepGoldTax;
	private final float[] upkeepLumberTax;
	private final float missDamageReduction;
	private final float attackNotifyRange;
	private final float attackNotifyDelay;
	private final float rallyZOffset;
	private final float scaledAnimTime;

	public CGameplayConstants(final DataTable parsedDataTable) {
		final Element miscData = parsedDataTable.get("Misc");
		// TODO use radians for half angle
		this.attackHalfAngle = (float) StrictMath.toDegrees(miscData.getFieldFloatValue("AttackHalfAngle"));
		this.maxCollisionRadius = miscData.getFieldFloatValue("MaxCollisionRadius");
		this.decayTime = miscData.getFieldFloatValue("DecayTime");
		this.callForHelp = miscData.getFieldFloatValue("CallForHelp");
		this.creepCallForHelp = miscData.getFieldFloatValue("CreepCallForHelp");
		this.aiCallForHelp = miscData.getFieldFloatValue("AICallForHelp");
		this.guardDistance = miscData.getFieldFloatValue("GuardDistance");
		this.maxGuardDistance = miscData.getFieldFloatValue("MaxGuardDistance");
		this.guardReturnTime = miscData.getFieldFloatValue("GuardReturnTime");
		this.boneDecayTime = miscData.getFieldFloatValue("BoneDecayTime");
		this.dissipateTime = miscData.getFieldFloatValue("DissipateTime");
		this.structureDecayTime = miscData.getFieldFloatValue("StructureDecayTime");
		this.bulletDeathTime = miscData.getFieldFloatValue("BulletDeathTime");
		this.closeEnoughRange = miscData.getFieldFloatValue("CloseEnoughRange");

		this.dawnTimeGameHours = miscData.getFieldFloatValue("Dawn");
		this.duskTimeGameHours = miscData.getFieldFloatValue("Dusk");
		this.gameDayHours = miscData.getFieldFloatValue("DayHours");
		this.gameDayLength = miscData.getFieldFloatValue("DayLength");

		this.buildingAngle = miscData.getFieldFloatValue("BuildingAngle");
		this.rootAngle = miscData.getFieldFloatValue("RootAngle");

		this.fogFlashTime = miscData.getFieldFloatValue("FogFlashTime");
		this.dyingRevealRadius = miscData.getFieldFloatValue("DyingRevealRadius");
		this.foggedAttackRevealRadius = miscData.getFieldFloatValue("FoggedAttackRevealRadius");
		
		this.canDisableDivineShield = miscData.getFieldValue("CanDeactivateDivineShield") != 0;

		final CDefenseType[] defenseTypeOrder = { CDefenseType.SMALL, CDefenseType.MEDIUM, CDefenseType.LARGE,
				CDefenseType.FORT, CDefenseType.NORMAL, CDefenseType.HERO, CDefenseType.DIVINE, CDefenseType.NONE, };
		this.damageBonusTable = new float[CAttackType.values().length][defenseTypeOrder.length];
		for (int i = 0; i < CAttackType.VALUES.length; i++) {
			Arrays.fill(this.damageBonusTable[i], 1.0f);
			final CAttackType attackType = CAttackType.VALUES[i];
			String fieldName = "DamageBonus" + attackType.getDamageKey();
			if (!miscData.hasField(fieldName) && attackType == CAttackType.SPELLS) {
				fieldName = "DamageBonus" + CAttackType.MAGIC.getDamageKey();
			}
			final String damageBonus = miscData.getField(fieldName);
			final String[] damageComponents = damageBonus.split(",");
			for (int j = 0; j < damageComponents.length; j++) {
				if (damageComponents[j].length() > 0) {
					final CDefenseType defenseType = defenseTypeOrder[j];
					try {
						this.damageBonusTable[i][defenseType.ordinal()] = Float.parseFloat(damageComponents[j]);
//						System.out.println(attackType + ":" + defenseType + ": " + damageComponents[j]);
					} catch (final NumberFormatException e) {
						throw new RuntimeException(fieldName, e);
					}
				}
			}
		}

		this.defenseArmor = miscData.getFieldFloatValue("DefenseArmor");

		final String damageBonus = miscData.getField("EtherealDamageBonus");
		final String[] damageComponents = damageBonus.split(",");
		this.etherealDamageBonus = new float[damageComponents.length + 1];
		this.etherealDamageBonus[this.etherealDamageBonus.length - 1] = 1;
		for (int j = 0; j < damageComponents.length; j++) {
			int iter = 0;
			if (j < 5) {
				iter = j + 1;
			} else if (j > 5) {
				iter = j;
			}
			/*
			 * The above reordering is to match the War3 attack type order. The ethereal
			 * table is organized:
			 * 
			 * Normal,Pierce,Siege,Magic,Chaos,Spells,Hero
			 * 
			 * 
			 * But the actual internal attack types are ordered:
			 * 
			 * Spells,Normal,Pierce,Siege,Magic,Chaos,Hero
			 */
			if (damageComponents[j].length() > 0) {
				try {
					this.etherealDamageBonus[iter] = Float.parseFloat(damageComponents[j]);
				} catch (final NumberFormatException e) {
					throw new RuntimeException("EtherealDamageBonus", e);
				}
			} else {
				this.etherealDamageBonus[iter] = 0;
			}
		}
		this.etherealDamageBonusAlly = miscData.getFieldValue("EtherealDamageBonusAlly") != 0;
		
		this.frostAttackSpeedDecrease = miscData.getFieldFloatValue("FrostAttackSpeedDecrease");
		this.frostMoveSpeedDecrease = miscData.getFieldFloatValue("FrostMoveSpeedDecrease");

		this.allowMultiBounce = miscData.getFieldValue("AllowMultiBounce") != 0;
		this.abolishMagicSmartDispel = miscData.getFieldValue("AbolishMagicDispelSmart") != 0;
		this.invulnerableSummonsTakeDispelDamage = miscData.getFieldValue("InvulnSummonDispelDamage") != 0;
		this.magicImmuneResistsDamage = miscData.getFieldValue("MagicImmunesResistDamage") != 0;
		this.magicImmuneResistsLeech = miscData.getFieldValue("MagicImmunesResistLeech") != 0;
		this.magicImmuneResistsThorns = miscData.getFieldValue("MagicImmunesResistThorns") != 0;
		this.magicImmuneResistsUltimates = miscData.getFieldValue("MagicImmunesResistUltimates") != 0;

		this.defendDeflection = miscData.getFieldValue("DefendDeflection") != 0;

		this.globalExperience = miscData.getFieldValue("GlobalExperience") != 0;
		this.maxLevelHeroesDrainExp = miscData.getFieldValue("MaxLevelHeroesDrainExp") != 0;
		this.buildingKillsGiveExp = miscData.getFieldValue("BuildingKillsGiveExp") != 0;

		// Measured: a map's cap of 0 makes the price 0 (HeroMaxReviveCostLumber); only a missing key caps nothing.
		this.heroMaxReviveCostGold = capField(miscData, "HeroMaxReviveCostGold");
		this.heroMaxReviveCostLumber = capField(miscData, "HeroMaxReviveCostLumber");
		this.heroMaxReviveTime = capField(miscData, "HeroMaxReviveTime");
		this.constructionRefundRate = miscData.getFieldFloatValue("ConstructionRefundRate");
		// Only a map's constants have this key; 0 is the game's own 100.
		final int foodCeilingField = miscData.getFieldValue("FoodCeiling");
		this.foodCeiling = foodCeilingField > 0 ? foodCeilingField : 100;
		this.upgradeRefundRate = miscData.getFieldFloatValue("UpgradeRefundRate");
		// Measured: a map's war3mapMisc.txt sets it; without the key a cancelled research gives everything back.
		this.researchRefundRate = miscData.hasFieldValue("ResearchRefundRate")
				? miscData.getFieldFloatValue("ResearchRefundRate")
				: 1.0f;
		// Measured: a map's war3mapMisc.txt rate applies to a cancelled unit in training, rounded down.
		this.trainRefundRate = miscData.hasFieldValue("TrainRefundRate")
				? miscData.getFieldFloatValue("TrainRefundRate")
				: 1.0f;
		// Measured: also for a revival cancelled while queued and for one whose altar dies, rounded down.
		this.reviveRefundRate = miscData.hasFieldValue("ReviveRefundRate")
				? miscData.getFieldFloatValue("ReviveRefundRate")
				: 1.0f;
		// Measured: a cancel then pays back less by the damage taken meanwhile (CUnitProduction.undamagedShare).
		this.constructionDamageRefundPenalty = miscData.getFieldValue("ConstructionDamageRefundPenalty") != 0;
		this.upgradeDamageRefundPenalty = miscData.getFieldValue("UpgradeDamageRefundPenalty") != 0;
		// Measured: when set, a magic-immune unit cannot be the target, as for other spells.
		this.ensnareIsMagic = miscData.getFieldValue("EnsnareIsMagic") != 0;
		this.webIsMagic = miscData.getFieldValue("WebIsMagic") != 0;
		this.displayEnemyInventory = !miscData.hasFieldValue("DisplayEnemyInventory")
				|| (miscData.getFieldValue("DisplayEnemyInventory") != 0);

		this.displayBuildingStatus = miscData.getFieldValue("DisplayBuildingStatus") != 0;
		// A Reforged key: stacking charges is on unless a map's constants turn it off.
		this.itemStackingEnabled = !miscData.hasFieldValue("ItemStackingEnabled")
				|| (miscData.getFieldValue("ItemStackingEnabled") != 0);
		this.illusionsBestowAuras = miscData.getFieldValue("IllusionsBestowAuras") != 0;
		// How far from a shop the neutral creeps notice something bought there; a Reforged data set may omit the keys.
		this.unitSaleAggroRange = miscData.hasFieldValue("UnitSaleAggroRange")
				? miscData.getFieldFloatValue("UnitSaleAggroRange")
				: 600f;
		this.morphLandClosest = !miscData.hasFieldValue("MorphLandClosest")
				|| (miscData.getFieldValue("MorphLandClosest") != 0);
		this.morphAlternateDisable = miscData.getFieldValue("MorphAlternateDisable") != 0;
		this.itemSaleAggroRange = miscData.hasFieldValue("ItemSaleAggroRange")
				? miscData.getFieldFloatValue("ItemSaleAggroRange")
				: 0f;
		this.abilSaleAggroRange = miscData.hasFieldValue("AbilSaleAggroRange")
				? miscData.getFieldFloatValue("AbilSaleAggroRange")
				: 0f;
		// Measured: a drain cannot be ordered on an ally for a resource the constants stop it transferring, and the
		// bonus above the maximum is not given when its constant is off.
		this.drainTransfersLife = !miscData.hasFieldValue("DrainTransfersLife")
				|| (miscData.getFieldValue("DrainTransfersLife") != 0);
		this.drainTransfersMana = !miscData.hasFieldValue("DrainTransfersMana")
				|| (miscData.getFieldValue("DrainTransfersMana") != 0);
		this.drainGivesBonusLife = !miscData.hasFieldValue("DrainGivesBonusLife")
				|| (miscData.getFieldValue("DrainGivesBonusLife") != 0);
		this.drainGivesBonusMana = !miscData.hasFieldValue("DrainGivesBonusMana")
				|| (miscData.getFieldValue("DrainGivesBonusMana") != 0);
		this.tradingIncSmall = miscData.hasFieldValue("TradingIncSmall") ? (int) miscData.getFieldValue("TradingIncSmall") : 100;
		this.tradingIncLarge = miscData.hasFieldValue("TradingIncLarge") ? (int) miscData.getFieldValue("TradingIncLarge") : 200;
		// Measured: with 0, Heal and Healing Wave cannot be ordered on an illusion.
		this.illusionsCanRestoreLife = !miscData.hasFieldValue("IllusionsCanRestoreLife")
				|| (miscData.getFieldValue("IllusionsCanRestoreLife") != 0);
		this.illusionsCanRestoreMana = !miscData.hasFieldValue("IllusionsCanRestoreMana")
				|| (miscData.getFieldValue("IllusionsCanRestoreMana") != 0);
		// Measured: with 0, an illusion takes no armor from Devotion Aura and no move speed from Unholy Aura. The
		// attack and attack speed keys changed nothing in any case measured, so they are not read.
		this.illusionsGetMoveSpeedBonus = !miscData.hasFieldValue("IllusionsGetMoveSpeedBonus")
				|| (miscData.getFieldValue("IllusionsGetMoveSpeedBonus") != 0);
		this.illusionsGetDefenseBonus = !miscData.hasFieldValue("IllusionsGetDefenseBonus")
				|| (miscData.getFieldValue("IllusionsGetDefenseBonus") != 0);
		this.moveSpeedBonusesStack = miscData.getFieldValue("MoveSpeedBonusesStack") != 0;
		this.animatedUnitsBestowAuras = miscData.getFieldValue("AnimatedUnitsBestowAuras") != 0;
		this.invisibleUnitsBestowAuras = miscData.getFieldValue("InvisibleUnitsBestowAuras") != 0;
		this.burrowedUnitsBestowAuras = miscData.getFieldValue("BurrowedUnitsBestowAuras") != 0;
		this.polymorphedUnitsBestowAuras = miscData.getFieldValue("PolymorphedUnitsBestowAuras") != 0;
		this.illusionsGetAutocast = miscData.getFieldValue("IllusionsGetAutocast") != 0;
		this.cycloneStasis = miscData.getFieldValue("CycloneStasis") != 0;
		this.depCheckAlias = !miscData.hasFieldValue("DepCheckAlias") || (miscData.getFieldValue("DepCheckAlias") != 0);
		this.etherealHealBonus = miscData.hasFieldValue("EtherealHealBonus")
				? miscData.getFieldFloatValue("EtherealHealBonus")
				: 1.0f;
		this.reactionDelay = miscData.hasFieldValue("ReactionDelay") ? miscData.getFieldFloatValue("ReactionDelay") : 0.25f;
		this.massTeleportCluster = !miscData.hasFieldValue("MassTeleportCluster")
				|| (miscData.getFieldValue("MassTeleportCluster") != 0);

		this.heroMaxAwakenCostGold = capField(miscData, "HeroMaxAwakenCostGold");
		this.heroMaxAwakenCostLumber = capField(miscData, "HeroMaxAwakenCostLumber");

		this.heroReviveManaStart = miscData.getFieldFloatValue("HeroReviveManaStart");
		this.heroReviveManaFactor = miscData.getFieldFloatValue("HeroReviveManaFactor");
		this.heroReviveLifeFactor = miscData.getFieldFloatValue("HeroReviveLifeFactor");
		this.heroAwakenManaStart = miscData.getFieldFloatValue("HeroAwakenManaStart");
		this.heroAwakenManaFactor = miscData.getFieldFloatValue("HeroAwakenManaFactor");
		this.heroAwakenLifeFactor = miscData.getFieldFloatValue("HeroAwakenLifeFactor");

		this.heroExpRange = miscData.getFieldValue("HeroExpRange");

		this.reviveBaseFactor = miscData.getFieldFloatValue("ReviveBaseFactor");
		this.reviveLevelFactor = miscData.getFieldFloatValue("ReviveLevelFactor");
		this.reviveBaseLumberFactor = miscData.getFieldFloatValue("ReviveBaseLumberFactor");
		this.reviveLumberLevelFactor = miscData.getFieldFloatValue("ReviveLumberLevelFactor");
		this.reviveMaxFactor = miscData.getFieldFloatValue("ReviveMaxFactor");
		this.reviveTimeFactor = miscData.getFieldFloatValue("ReviveTimeFactor");
		this.reviveMaxTimeFactor = miscData.getFieldFloatValue("ReviveMaxTimeFactor");

		this.awakenBaseFactor = miscData.getFieldFloatValue("AwakenBaseFactor");
		this.awakenLevelFactor = miscData.getFieldFloatValue("AwakenLevelFactor");
		this.awakenBaseLumberFactor = miscData.getFieldFloatValue("AwakenBaseLumberFactor");
		this.awakenLumberLevelFactor = miscData.getFieldFloatValue("AwakenLumberLevelFactor");
		this.awakenMaxFactor = miscData.getFieldFloatValue("AwakenMaxFactor");

		this.maxHeroLevel = miscData.getFieldValue("MaxHeroLevel");
		this.maxUnitLevel = miscData.getFieldValue("MaxUnitLevel");

		this.needHeroXPFormulaA = miscData.getFieldFloatValue("NeedHeroXPFormulaA");
		this.needHeroXPFormulaB = miscData.getFieldFloatValue("NeedHeroXPFormulaB");
		this.needHeroXPFormulaC = miscData.getFieldFloatValue("NeedHeroXPFormulaC");
		this.grantHeroXPFormulaA = miscData.getFieldValue("GrantHeroXPFormulaA");
		this.grantHeroXPFormulaB = miscData.getFieldValue("GrantHeroXPFormulaB");
		this.grantHeroXPFormulaC = miscData.getFieldValue("GrantHeroXPFormulaC");
		this.grantNormalXPFormulaA = miscData.getFieldValue("GrantNormalXPFormulaA");
		this.grantNormalXPFormulaB = miscData.getFieldValue("GrantNormalXPFormulaB");
		this.grantNormalXPFormulaC = miscData.getFieldValue("GrantNormalXPFormulaC");

		// NeedHeroXP is the total experience for each level, starting at level 2 (200, 500, 900, 1400...).
		this.needHeroXpSum = parseHeroXpTable(miscData.getField("NeedHeroXP"), this.needHeroXPFormulaA,
				this.needHeroXPFormulaB, this.needHeroXPFormulaC, this.maxHeroLevel);
		// The last entry repeats the one before it: no level beyond the cap needs more experience.
		if (this.needHeroXpSum.length > 1) {
			this.needHeroXpSum[this.needHeroXpSum.length - 1] = this.needHeroXpSum[this.needHeroXpSum.length - 2];
		}
		this.needHeroXp = new int[this.needHeroXpSum.length];
		for (int i = 0; i < this.needHeroXp.length; i++) {
			this.needHeroXp[i] = i == 0 ? this.needHeroXpSum[i] : this.needHeroXpSum[i] - this.needHeroXpSum[i - 1];
		}
		this.grantHeroXp = parseTable(miscData.getField("GrantHeroXP"), this.grantHeroXPFormulaA,
				this.grantHeroXPFormulaB, this.grantHeroXPFormulaC, this.maxHeroLevel);
		this.grantNormalXp = parseTable(miscData.getField("GrantNormalXP"), this.grantNormalXPFormulaA,
				this.grantNormalXPFormulaB, this.grantNormalXPFormulaC, this.maxUnitLevel, 1);
		this.heroFactorXp = parseIntArray(miscData.getField("HeroFactorXP"));
		this.upkeepUsage = parseIntArray(miscData.getField("UpkeepUsage"));
		this.upkeepGoldTax = parseFloatArray(miscData.getField("UpkeepGoldTax"));
		this.upkeepLumberTax = parseFloatArray(miscData.getField("UpkeepLumberTax"));
		this.summonedKillFactor = miscData.getFieldFloatValue("SummonedKillFactor");
		this.strAttackBonus = miscData.getFieldFloatValue("StrAttackBonus");
		this.strHitPointBonus = miscData.getFieldFloatValue("StrHitPointBonus");
		this.strRegenBonus = miscData.getFieldFloatValue("StrRegenBonus");
		this.intManaBonus = miscData.getFieldFloatValue("IntManaBonus");
		this.intRegenBonus = miscData.getFieldFloatValue("IntRegenBonus");
		this.agiDefenseBonus = miscData.getFieldFloatValue("AgiDefenseBonus");
		this.agiDefenseBase = miscData.getFieldFloatValue("AgiDefenseBase");
		this.agiMoveBonus = miscData.getFieldFloatValue("AgiMoveBonus");
		this.agiAttackSpeedBonus = miscData.getFieldFloatValue("AgiAttackSpeedBonus");

		this.heroAbilityLevelSkip = miscData.getFieldValue("HeroAbilityLevelSkip");

		this.dropItemRange = miscData.getFieldFloatValue("DropItemRange");
		this.giveItemRange = miscData.getFieldFloatValue("GiveItemRange");
		this.pickupItemRange = miscData.getFieldFloatValue("PickupItemRange");
		this.pawnItemRange = miscData.getFieldFloatValue("PawnItemRange");
		this.pawnItemRate = miscData.getFieldFloatValue("PawnItemRate");
		this.neutralBuildingPollPeriod = miscData.getFieldFloatValue("NeutralBuildingPollPeriod");

		this.followRange = miscData.getFieldFloatValue("FollowRange");
		this.structureFollowRange = miscData.getFieldFloatValue("StructureFollowRange");
		this.followItemRange = miscData.getFieldFloatValue("FollowItemRange");

		this.spellCastRangeBuffer = miscData.getFieldFloatValue("SpellCastRangeBuffer");

		this.relativeUpgradeCosts = miscData.getFieldValue("RelativeUpgradeCost") == 0;

		this.minUnitSpeed = miscData.getFieldFloatValue("MinUnitSpeed");
		this.maxUnitSpeed = miscData.getFieldFloatValue("MaxUnitSpeed");
		this.minBldgSpeed = miscData.getFieldFloatValue("MinBldgSpeed");
		this.maxBldgSpeed = miscData.getFieldFloatValue("MaxBldgSpeed");

		this.chanceToMiss = miscData.getFieldFloatValue("ChanceToMiss");
		this.missDamageReduction = miscData.getFieldFloatValue("MissDamageReduction");
		this.attackNotifyRange = miscData.hasField("AttackNotifyRange") ? miscData.getFieldFloatValue("AttackNotifyRange")
				: 1250f;
		this.attackNotifyDelay = miscData.hasField("AttackNotifyDelay") ? miscData.getFieldFloatValue("AttackNotifyDelay")
				: 30f;
		this.rallyZOffset = miscData.hasField("RallyZOffset") ? miscData.getFieldFloatValue("RallyZOffset") : 200f;
		this.scaledAnimTime = miscData.hasField("ScaledAnimTime") ? miscData.getFieldFloatValue("ScaledAnimTime") : 60f;
	}

	public float getAttackHalfAngle() {
		return this.attackHalfAngle;
	}

	public float getDamageRatioAgainst(final CAttackType attackType, final CDefenseType defenseType) {
		return this.damageBonusTable[attackType.ordinal()][defenseType.ordinal()];
	}

	/**
	 * The table is one run of rows (spells, normal, pierce, siege, magic, chaos, hero), so the armor index one past
	 * the last type reads the next attack type's small column: normal against index 8 gets pierce against small.
	 * Measured on 1.29: indexes beyond that hit as unarmored and below the first type small stands in. The hero row
	 * has no next row: its one-past cell is the word that follows the table in memory, a tiny positive float (about
	 * 2.15e-38), so a hero attack on armor 8 deals practically nothing.
	 */
	public float getDamageRatioAgainst(final CAttackType attackType, final int defenseTypeIndex) {
		final int columns = CDefenseType.VALUES.length;
		if (defenseTypeIndex < columns) {
			return this.damageBonusTable[attackType.ordinal()][Math.max(0, defenseTypeIndex)];
		}
		final int nextRow = attackType.ordinal() + 1;
		if (defenseTypeIndex > columns) {
			return this.damageBonusTable[attackType.ordinal()][CDefenseType.NONE.ordinal()];
		}
		if (nextRow > CAttackType.HERO.ordinal()) {
			return HERO_PAST_TABLE_RATIO;
		}
		return this.damageBonusTable[nextRow][CDefenseType.SMALL.ordinal()];
	}

	private static final float HERO_PAST_TABLE_RATIO = 2.14699664e-38f;

	public float getMaxCollisionRadius() {
		return this.maxCollisionRadius;
	}

	public float getDecayTime() {
		return this.decayTime;
	}

	public float getCallForHelp() {
		return this.callForHelp;
	}

	public float getCreepCallForHelp() {
		return this.creepCallForHelp;
	}

	public float getAICallForHelp() {
		return this.aiCallForHelp;
	}

	public float getGuardDistance() {
		return this.guardDistance;
	}

	public float getMaxGuardDistance() {
		return this.maxGuardDistance;
	}

	public float getGuardReturnTime() {
		return this.guardReturnTime;
	}

	public float getBoneDecayTime() {
		return this.boneDecayTime;
	}

	public float getDissipateTime() {
		return this.dissipateTime;
	}

	public float getBulletDeathTime() {
		return this.bulletDeathTime;
	}

	public float getCloseEnoughRange() {
		return this.closeEnoughRange;
	}

	public float getGameDayHours() {
		return this.gameDayHours;
	}

	public float getGameDayLength() {
		return this.gameDayLength;
	}

	public float getDawnTimeGameHours() {
		return this.dawnTimeGameHours;
	}

	public float getDuskTimeGameHours() {
		return this.duskTimeGameHours;
	}

	public float getStructureDecayTime() {
		return this.structureDecayTime;
	}

	public float getBuildingAngle() {
		return this.buildingAngle;
	}

	public float getRootAngle() {
		return this.rootAngle;
	}

	public float getFogFlashTime() {
		return fogFlashTime;
	}

	public float getDyingRevealRadius() {
		return dyingRevealRadius;
	}

	public float getFoggedAttackRevealRadius() {
		return foggedAttackRevealRadius;
	}

	public float getDefenseArmor() {
		return this.defenseArmor;
	}

	/** Armor below zero is cut toward zero and read from a fixed table that stops at 20 whatever DefenseArmor says. */
	private static final float[] NEGATIVE_ARMOR_DAMAGE_RATIO = { 1.0f, 1.06f, 1.1164f, 1.16941f, 1.21925f, 1.26609f,
			1.31013f, 1.35152f, 1.39043f, 1.427f, 1.46138f, 1.4937f, 1.52407f, 1.55263f, 1.57947f, 1.6047f, 1.62842f,
			1.65072f, 1.67167f, 1.69137f, 1.70989f };

	/** The share of a normal hit that a unit with this armor takes. */
	public float getDamageRatioFromDefense(final float defense) {
		if (defense >= 0) {
			return 1f - ((defense * this.defenseArmor) / (1 + (this.defenseArmor * defense)));
		}
		return NEGATIVE_ARMOR_DAMAGE_RATIO[Math.min((int) -defense, NEGATIVE_ARMOR_DAMAGE_RATIO.length - 1)];
	}

	public boolean isCanDisableDivineShield() {
		return canDisableDivineShield;
	}

	public float[] getEtherealDamageBonus() {
		return etherealDamageBonus;
	}

	public boolean isEtherealDamageBonusAlly() {
		return etherealDamageBonusAlly;
	}

	public float getFrostAttackSpeedDecrease() {
		return frostAttackSpeedDecrease;
	}

	public float getFrostMoveSpeedDecrease() {
		return frostMoveSpeedDecrease;
	}

	public boolean isAllowMultiBounce() {
		return allowMultiBounce;
	}

	public boolean isAbolishMagicSmartDispel() {
		return abolishMagicSmartDispel;
	}

	public boolean isInvulnerableSummonsTakeDispelDamage() {
		return invulnerableSummonsTakeDispelDamage;
	}

	public boolean isMagicImmuneResistsDamage() {
		return magicImmuneResistsDamage;
	}

	public boolean isMagicImmuneResistsLeech() {
		return magicImmuneResistsLeech;
	}

	public boolean isMagicImmuneResistsThorns() {
		return magicImmuneResistsThorns;
	}

	public boolean isMagicImmuneResistsUltimates() {
		return magicImmuneResistsUltimates;
	}

	public boolean isDefendDeflection() {
		return defendDeflection;
	}

	public boolean isGlobalExperience() {
		return this.globalExperience;
	}

	public boolean isMaxLevelHeroesDrainExp() {
		return this.maxLevelHeroesDrainExp;
	}

	public boolean isBuildingKillsGiveExp() {
		return this.buildingKillsGiveExp;
	}

	public int getHeroAbilityLevelSkip() {
		return this.heroAbilityLevelSkip;
	}

	public int getHeroExpRange() {
		return this.heroExpRange;
	}

	public int getMaxHeroLevel() {
		return this.maxHeroLevel;
	}

	public float getSummonedKillFactor() {
		return this.summonedKillFactor;
	}

	public float getStrAttackBonus() {
		return this.strAttackBonus;
	}

	public float getStrHitPointBonus() {
		return this.strHitPointBonus;
	}

	public float getStrRegenBonus() {
		return this.strRegenBonus;
	}

	public float getIntManaBonus() {
		return this.intManaBonus;
	}

	public float getIntRegenBonus() {
		return this.intRegenBonus;
	}

	public float getAgiDefenseBonus() {
		return this.agiDefenseBonus;
	}

	public float getAgiDefenseBase() {
		return this.agiDefenseBase;
	}

	public float getAgiMoveBonus() {
		return this.agiMoveBonus;
	}

	public float getAgiAttackSpeedBonus() {
		return this.agiAttackSpeedBonus;
	}

	public float getHeroFactorXp(final int level) {
		return getTableValue(this.heroFactorXp, level) / 100f;
	}

	public int getNeedHeroXP(final int level) {
		return getTableValue(this.needHeroXp, level);
	}

	public int getNeedHeroXPSum(final int level) {
		return getTableValue(this.needHeroXpSum, level);
	}

	public int getGrantHeroXP(final int level) {
		return getTableValue(this.grantHeroXp, level);
	}

	public int getGrantNormalXP(final int level) {
		return getTableValue(this.grantNormalXp, level);
	}

	public float getDropItemRange() {
		return this.dropItemRange;
	}

	public float getPickupItemRange() {
		return this.pickupItemRange;
	}

	public float getGiveItemRange() {
		return this.giveItemRange;
	}

	public float getPawnItemRange() {
		return this.pawnItemRange;
	}

	public int getPawnItemValue(final int cost) {
		// rates such as 0.7f sit just below their decimal value; the bias keeps whole products whole
		return (int) ((cost * this.pawnItemRate) + 0.001f);
	}

	public float getNeutralBuildingPollPeriod() {
		return this.neutralBuildingPollPeriod;
	}

	public float getFollowRange() {
		return this.followRange;
	}

	public float getSpellCastRangeBuffer() {
		return this.spellCastRangeBuffer;
	}

	public int getHeroReviveGoldCost(final int originalCost, final int level) {
		final int goldRevivalCost = (int) (originalCost
				* (this.reviveBaseFactor + (this.reviveLevelFactor * (level - 1))));
		return capped(Math.min(goldRevivalCost, (int) (originalCost * this.reviveMaxFactor)),
				this.heroMaxReviveCostGold);
	}

	private static int capped(final int value, final int cap) {
		return cap >= 0 ? Math.min(value, cap) : value;
	}

	private static int capField(final Element miscData, final String key) {
		return miscData.hasFieldValue(key) ? miscData.getFieldValue(key) : -1;
	}

	public int getHeroReviveLumberCost(final int originalCost, final int level) {
		final int lumberRevivalCost = (int) (originalCost
				* (this.reviveBaseLumberFactor + (this.reviveLumberLevelFactor * (level - 1))));
		return capped(Math.min(lumberRevivalCost, (int) (originalCost * this.reviveMaxFactor)),
				this.heroMaxReviveCostLumber);
	}

	public int getHeroReviveTime(final int originalTime, final int level) {
		final int revivalTime = (int) (originalTime * level * this.reviveTimeFactor);
		return capped(Math.min(revivalTime, (int) (originalTime * this.reviveMaxTimeFactor)),
				this.heroMaxReviveTime);
	}

	/** The food cap ceiling the players who take part in the game start with. */
	public int getFoodCeiling() {
		return this.foodCeiling;
	}

	public float getConstructionRefundRate() {
		return this.constructionRefundRate;
	}

	public float getUpgradeRefundRate() {
		return this.upgradeRefundRate;
	}

	public float getResearchRefundRate() {
		return this.researchRefundRate;
	}

	public float getTrainRefundRate() {
		return this.trainRefundRate;
	}

	public float getReviveRefundRate() {
		return this.reviveRefundRate;
	}

	public boolean isConstructionDamageRefundPenalty() {
		return this.constructionDamageRefundPenalty;
	}

	public boolean isUpgradeDamageRefundPenalty() {
		return this.upgradeDamageRefundPenalty;
	}

	public boolean isEnsnareIsMagic() {
		return this.ensnareIsMagic;
	}

	public boolean isWebIsMagic() {
		return this.webIsMagic;
	}

	public boolean isDisplayEnemyInventory() {
		return this.displayEnemyInventory;
	}

	public boolean isItemStackingEnabled() {
		return this.itemStackingEnabled;
	}

	public boolean isDisplayBuildingStatus() {
		return this.displayBuildingStatus;
	}

	public boolean isIllusionsCanRestoreLife() {
		return this.illusionsCanRestoreLife;
	}

	public boolean isIllusionsCanRestoreMana() {
		return this.illusionsCanRestoreMana;
	}

	public boolean isDrainTransfersLife() {
		return this.drainTransfersLife;
	}

	public boolean isDrainTransfersMana() {
		return this.drainTransfersMana;
	}

	public boolean isDrainGivesBonusLife() {
		return this.drainGivesBonusLife;
	}

	public boolean isDrainGivesBonusMana() {
		return this.drainGivesBonusMana;
	}

	public int getTradingIncSmall() {
		return this.tradingIncSmall;
	}

	public int getTradingIncLarge() {
		return this.tradingIncLarge;
	}

	public boolean isIllusionsGetMoveSpeedBonus() {
		return this.illusionsGetMoveSpeedBonus;
	}

	/** Whether the flat speed bonuses of several items (two pairs of boots) add up; otherwise the largest counts. */
	public boolean isMoveSpeedBonusesStack() {
		return this.moveSpeedBonusesStack;
	}

	public boolean isIllusionsGetDefenseBonus() {
		return this.illusionsGetDefenseBonus;
	}

	/** Whether a unit ordered to land over ground it cannot stand on lands on the closest ground it can. */
	public boolean isMorphLandClosest() {
		return this.morphLandClosest;
	}

	/** Whether a hero in a changed form is without its Evasion, Immolation and Mana Burn until it changes back. */
	public boolean isMorphAlternateDisable() {
		return this.morphAlternateDisable;
	}

	public float getUnitSaleAggroRange() {
		return this.unitSaleAggroRange;
	}

	public float getItemSaleAggroRange() {
		return this.itemSaleAggroRange;
	}

	public float getAbilSaleAggroRange() {
		return this.abilSaleAggroRange;
	}

	public boolean isIllusionsBestowAuras() {
		return this.illusionsBestowAuras;
	}

	public boolean isAnimatedUnitsBestowAuras() {
		return this.animatedUnitsBestowAuras;
	}

	public boolean isInvisibleUnitsBestowAuras() {
		return this.invisibleUnitsBestowAuras;
	}

	public boolean isBurrowedUnitsBestowAuras() {
		return this.burrowedUnitsBestowAuras;
	}

	public boolean isPolymorphedUnitsBestowAuras() {
		return this.polymorphedUnitsBestowAuras;
	}

	public boolean isIllusionsGetAutocast() {
		return this.illusionsGetAutocast;
	}

	/** Whether an ability's requirements are looked up by its own id, not by that of the ability it was made from. */
	public boolean isDepCheckAlias() {
		return this.depCheckAlias;
	}

	/** Whether no dispel ends a Cyclone, whatever the ability itself says. */
	public boolean isCycloneStasis() {
		return this.cycloneStasis;
	}

	public float getEtherealHealBonus() {
		return this.etherealHealBonus;
	}

	public float getReactionDelay() {
		return this.reactionDelay;
	}

	/** Off makes every Mass Teleport keep the units' places round the caster, whatever the ability's own data says. */
	public boolean isMassTeleportCluster() {
		return this.massTeleportCluster;
	}

	public int getHeroAwakenGoldCost(final int originalCost, final int level) {
		final int goldAwakenCost = (int) (originalCost
				* (this.awakenBaseFactor + (this.awakenLevelFactor * (level - 1))));
		return capped(Math.min(goldAwakenCost, (int) (originalCost * this.awakenMaxFactor)),
				this.heroMaxAwakenCostGold);
	}

	public int getHeroAwakenLumberCost(final int originalCost, final int level) {
		final int lumberAwakenCost = (int) (originalCost
				* (this.awakenBaseLumberFactor + (this.awakenLumberLevelFactor * (level - 1))));
		return capped(Math.min(lumberAwakenCost, (int) (originalCost * this.awakenMaxFactor)),
				this.heroMaxAwakenCostLumber);
	}

	public float getHeroAwakenLifeFactor() {
		return this.heroAwakenLifeFactor;
	}

	public float getHeroAwakenManaFactor() {
		return this.heroAwakenManaFactor;
	}

	public float getHeroAwakenManaStart() {
		return this.heroAwakenManaStart;
	}

	public float getHeroReviveLifeFactor() {
		return this.heroReviveLifeFactor;
	}

	public float getHeroReviveManaFactor() {
		return this.heroReviveManaFactor;
	}

	public float getHeroReviveManaStart() {
		return this.heroReviveManaStart;
	}

	public boolean isRelativeUpgradeCosts() {
		return this.relativeUpgradeCosts;
	}

	public float getMinUnitSpeed() {
		return minUnitSpeed;
	}

	public float getMaxUnitSpeed() {
		return maxUnitSpeed;
	}

	public float getMinBldgSpeed() {
		return minBldgSpeed;
	}

	public float getMaxBldgSpeed() {
		return maxBldgSpeed;
	}

	public float getChanceToMiss() {
		return chanceToMiss;
	}

	public float getAttackNotifyRange() {
		return this.attackNotifyRange;
	}

	public float getAttackNotifyDelay() {
		return this.attackNotifyDelay;
	}

	public float getRallyZOffset() {
		return this.rallyZOffset;
	}

	public float getScaledAnimTime() {
		return this.scaledAnimTime;
	}

	public float getMissDamageReduction() {
		return missDamageReduction;
	}

	private static int getTableValue(final int[] table, int level) {
		if (level <= 0) {
			return 0;
		}
		if (level > table.length) {
			level = table.length;
		}
		return table[level - 1];
	}

	/*
	 * This incorporates the function "f(x)" documented both on
	 * http://classic.battle.net/war3/basics/heroes.shtml and also on MiscGame.txt.
	 */
	private static int[] parseTable(final String txt, final int formulaA, final int formulaB, final int formulaC,
			final int tableSize) {
		return parseTable(txt, formulaA, formulaB, formulaC, tableSize, 0);
	}

	/**
	 * firstLevel is the x of the first entry in f(x): GrantNormalXP starts at unit level 1 (25, 40, 60, 85...),
	 * NeedHeroXP at hero level 2.
	 */
	private static int[] parseTable(final String txt, final int formulaA, final int formulaB, final int formulaC,
			final int tableSize, final int firstLevel) {
		final String[] splitTxt = txt.split(",");
		final int[] result = new int[tableSize];
		for (int i = 0; i < tableSize; i++) {
			if (i < splitTxt.length) {
				result[i] = ABDataText.parseInt(splitTxt[i]);
			} else {
				result[i] = (formulaA * result[i - 1]) + (formulaB * (i + firstLevel)) + formulaC;
			}
		}
		return result;
	}

	/**
	 * The hero table's factors may be fractions; each entry is worked out in single precision and cut to a whole
	 * number before the next one builds on it.
	 */
	static int[] parseHeroXpTable(final String txt, final float formulaA, final float formulaB, final float formulaC,
			final int tableSize) {
		final String[] splitTxt = txt.split(",");
		final int[] result = new int[tableSize];
		for (int i = 0; i < tableSize; i++) {
			if (i < splitTxt.length) {
				result[i] = ABDataText.parseInt(splitTxt[i]);
			} else {
				// the first entry is level 2
				result[i] = (int) ((float) ((float) (formulaA * result[i - 1]) + (float) (formulaB * (i + 2)))
						+ formulaC);
			}
		}
		return result;
	}

	public int getUpkeepLevel(final int foodUsed) {
		int level = 0;
		while ((level < this.upkeepUsage.length) && (foodUsed > this.upkeepUsage[level])) {
			level++;
		}
		return level;
	}

	public int[] getUpkeepUsage() {
		return this.upkeepUsage;
	}

	public float[] getUpkeepGoldTax() {
		return this.upkeepGoldTax;
	}

	public float[] getUpkeepLumberTax() {
		return this.upkeepLumberTax;
	}

	public int applyUpkeepGoldTax(final int gold, final int foodUsed) {
		return applyTax(gold, this.upkeepGoldTax, getUpkeepLevel(foodUsed));
	}

	public int applyUpkeepLumberTax(final int lumber, final int foodUsed) {
		return applyTax(lumber, this.upkeepLumberTax, getUpkeepLevel(foodUsed));
	}

	private static int applyTax(final int amount, final float[] taxes, final int level) {
		if (taxes.length == 0) {
			return amount;
		}
		return Math.round(amount * (1 - taxes[Math.min(level, taxes.length - 1)]));
	}

	private static float[] parseFloatArray(final String txt) {
		final String[] splitTxt = txt.split(",");
		final float[] result = new float[splitTxt.length];
		for (int i = 0; i < splitTxt.length; i++) {
			result[i] = ABDataText.parseFloat(splitTxt[i]);
		}
		return result;
	}

	private static int[] parseIntArray(final String txt) {
		final String[] splitTxt = txt.split(",");
		final int[] result = new int[splitTxt.length];
		for (int i = 0; i < splitTxt.length; i++) {
			result[i] = ABDataText.parseInt(splitTxt[i]);
		}
		return result;
	}
}
