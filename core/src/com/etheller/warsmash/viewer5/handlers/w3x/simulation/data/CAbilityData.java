package com.etheller.warsmash.viewer5.handlers.w3x.simulation.data;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.units.LevelFieldNames;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIdUtils;
import com.etheller.warsmash.units.ObjectData;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityGenericDoNothing;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityGenericSelfTargetOrder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityDropInstant;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemBundleOfLumber;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemChestOfGold;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemExperienceGain;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemFigurineSummon;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemAntiMagicShell;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemAreaBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemAreaRestore;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemFlag;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemBlightPlacement;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemGlyph;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemMonsterLure;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemRebirth;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemRecall;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemRetrain;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemShadowSight;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemSightBonus;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemSpellBook;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemTinyStructure;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemStaffHome;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemVampiricPotion;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemHeal;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemTownPortal;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemWeb;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemLevelGain;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemManaBonus;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemManaSteal;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemManaRegain;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemPermanentLifeGain;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemRitualDagger;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemTalentPoint;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityEntangledMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.neutral.CAbilityWander;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.neutral.CAbilityWayGate;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.nightelf.eattree.CAbilityEatTree;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.nightelf.moonwell.CAbilityMoonWell;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.nightelf.root.CAbilityEntangleGoldMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.human.bloodmage.CAbilitySiphonMana;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.keeper.CAbilityEntanglingRoots;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.item.CAbilitySoulTrap;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.item.CAbilityCastOnEvent;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.champion.CAbilityChallenge;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.champion.CAbilityConeStrike;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.champion.CAbilityDashStrike;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.champion.CAbilityEmpoweredAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.champion.CAbilityEncourage;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.champion.CAbilityGrowingArmor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.champion.CAbilityGuardStance;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.champion.CAbilityHeavyStrike;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.champion.CAbilityHolyFire;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.champion.CAbilityInspiringPresence;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.champion.CAbilityLendAbilities;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.champion.CAbilityLifeForPower;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.champion.CAbilityMarkingShot;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.champion.CAbilityMindControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.champion.CAbilitySpellWeakness;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.champion.CAbilityStackingStrikes;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.champion.CAbilitySurgeOfHealing;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.champion.CAbilityTether;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.item.CAbilityUnitBonus;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitBonus;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.item.CAbilityWandOfIllusion;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.cryptlord.CAbilityLocustSwarm;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.orc.blademaster.CAbilityMirrorImage;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.orc.farseer.CAbilityFarSight;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.orc.shadowhunter.CAbilityBigBadVoodoo;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.deathknight.CAbilityAnimateDead;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.keeper.CAbilityTranquility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.moonpriestess.CAbilityStarfall;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.warden.CAbilityFanOfKnives;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.lich.CAbilityDeathAndDecay;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.lich.CAbilityFrostNova;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.human.bloodmage.phoenix.CAbilitySummonPhoenix;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.human.archmage.CAbilityBlizzard;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.human.archmage.CAbilityMassTeleport;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.human.archmage.CAbilitySummonWaterElemental;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.human.mountainking.CAbilityAvatar;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.human.paladin.CAbilityDivineShield;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.human.paladin.CAbilityHolyLight;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.human.paladin.CAbilityResurrect;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.human.mountainking.CAbilityThunderBolt;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.human.unit.CAbilityAreaDetection;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.human.unit.CAbilityCloud;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.human.unit.CAbilityControlMagic;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.human.unit.CAbilitySpellSteal;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.human.unit.CAbilitySunderingBlades;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.beastmaster.CAbilitySummonGrizzly;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.beastmaster.CAbilitySummonHawk;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.beastmaster.CAbilitySummonQuilbeast;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.beastmaster.CAbilityStampede;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.brewmaster.CAbilityBreathOfFire;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.brewmaster.CAbilityDrunkenHaze;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.brewmaster.CAbilityStormEarthAndFire;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.darkranger.CAbilityCharm;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.sappers.CAbilityKaboom;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.seawitch.CAbilityForkedLightning;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.seawitch.CAbilityMonsoon;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.archimonde.CAbilityFingerOfDeath;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.creeps.CAbilityHurlBoulder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.creeps.CAbilityDeathDamage;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.creeps.CAbilityChargeGoldAndLumber;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.creeps.CAbilityNeutralDetection;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.creeps.CAbilityMindRot;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.firelord.CAbilityLavaSpawn;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.sappers.CAbilityMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.creeps.CAbilityPermanentImmolation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.alchemist.CAbilityHealingSpray;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.alchemist.CAbilityAcidBomb;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.alchemist.CAbilityTransmute;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.tinker.CAbilityClusterRockets;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.tinker.CAbilityDemolish;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.seawitch.CAbilityTornadoDamage;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.seawitch.CAbilityTornadoSpin;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.seawitch.CAbilityTornadoWander;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.tinker.CAbilityFactory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.tinker.CAbilityPocketFactory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.demonhunter.CAbilityManaBurn;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.keeper.CAbilityForceOfNature;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.moonpriestess.CAbilitySummonOwlScout;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.units.CAbilityBouncingMissileFilter;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.units.CAbilityCyclone;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.units.CAbilityDecouple;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.units.CAbilityHardenedSkin;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.units.CAbilityManaFlare;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.units.CAbilityPhaseShift;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.units.CAbilitySentinel;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.units.CAbilityShadowmeld;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.units.CAbilityTaunt;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.units.CAbilityTreeOfLifeArt;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.units.CAbilityUltravision;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.units.CAbilityWarClub;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.warden.CAbilityBlink;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.orc.blademaster.CAbilityWhirlWind;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.orc.farseer.CAbilityChainLightning;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.orc.farseer.CAbilityFeralSpirit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.deathknight.CAbilityDarkRitual;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.deathknight.CAbilityDeathCoil;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.deathknight.CAbilityDeathPact;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.CAbilityType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.CAbilityTypeDefinition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.CAbilityTypeDefinitionAcolyteHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.CAbilityTypeDefinitionAwakenHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.CAbilityTypeDefinitionBlight;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.CAbilityTypeDefinitionBlightedGoldMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.CAbilityTypeDefinitionCargoHold;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityBattleStations;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityBackpack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityEquipment;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.orc.units.CAbilityAncestralSpirit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.orc.units.CAbilityDevour;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.orc.units.CAbilityDevourCargo;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.orc.units.CAbilityEnsnare;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.orc.units.CAbilityLightningShield;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.orc.units.CAbilityPillage;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.orc.units.CAbilitySpiritLink;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.orc.units.CAbilityUnstableConcoction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.units.CAbilityAbsorbMana;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.units.CAbilityAntiMagicShell;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.units.CAbilityCreateCorpse;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.units.CAbilityDiseaseCloud;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.units.CAbilityDropCorpses;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.units.CAbilityExhumeCorpses;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.units.CAbilityGetCorpse;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.units.CAbilityPossession;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.units.CAbilityPrioritize;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.units.CAbilityUnsummon;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.units.CAbilityWeb;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.CAbilityTypeDefinitionCargoHoldBurrow;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.CAbilityTypeDefinitionCargoHoldCorpses;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.CAbilityTypeDefinitionCargoHoldEntangledMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.CAbilityTypeDefinitionCarrionSwarmDummy;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.CAbilityTypeDefinitionChannel;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.CAbilityTypeDefinitionColdArrows;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.CAbilityTypeDefinitionDrop;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.CAbilityTypeDefinitionGoldMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.CAbilityTypeDefinitionGoldMineOverlayed;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.CAbilityTypeDefinitionHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.CAbilityTypeDefinitionHarvestLumber;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.CAbilityTypeDefinitionHumanRepair;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.CAbilityTypeDefinitionImmolation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.CAbilityTypeDefinitionInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.CAbilityTypeDefinitionInvulnerable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.CAbilityTypeDefinitionEngineeringUpgrade;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.CAbilityTypeDefinitionItemAttackBonus;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.CAbilityTypeDefinitionItemDefenseBonus;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.CAbilityTypeDefinitionItemHeal;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.CAbilityTypeDefinitionItemLifeBonus;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.CAbilityTypeDefinitionItemManaRegain;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.CAbilityTypeDefinitionItemPermanentStatGain;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.CAbilityTypeDefinitionItemStatBonus;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.CAbilityTypeDefinitionLoad;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.CAbilityTypeDefinitionNeutralBuilding;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.CAbilityTypeDefinitionPhoenixFire;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.CAbilityTypeDefinitionRally;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.CAbilityTypeDefinitionRepair;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.CAbilityTypeDefinitionReturnResources;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.CAbilityTypeDefinitionRoot;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.CAbilityTypeDefinitionShopPurchaseItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.CAbilityTypeDefinitionShopSharing;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.CAbilityTypeDefinitionSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.CAbilityTypeDefinitionStandDown;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.CAbilityTypeDefinitionTalents;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.CAbilityTypeDefinitionWispHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.jass.CAbilityTypeJassDefinition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderConfiguration;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderDupe;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderParser;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderParserUtil;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.types.definitions.impl.CAbilityTypeDefinitionAbilityTemplateBuilder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuffType;

public class CAbilityData {

	private final ObjectData abilityData;
	private final int mapGameVersion;
	private Map<War3ID, CAbilityType<?>> aliasToAbilityType = new HashMap<>();
	private final Map<War3ID, CAbilityTypeDefinition> codeToAbilityTypeDefinition = new HashMap<>();

	private final List<String> abilityCompatibility;
	private final Map<String, Integer> customOrderNameToId = new HashMap<>();
	private final Map<Integer, String> customOrderIdToName = new HashMap<>();
	private final Map<War3ID, Set<Integer>> aliasToCustomOrderIds = new HashMap<>();
	/** Built-in names of newer games' orders (past the 1.29 table) that an ability of the loaded data names. */
	private final Set<String> newerOrderNames = new HashSet<>();

	public CAbilityData(final ObjectData abilityData, final int mapGameVersion,
			final List<String> abilityCompatibility) {
		this.abilityData = abilityData;
		this.mapGameVersion = mapGameVersion;
		this.abilityCompatibility = abilityCompatibility;
		this.aliasToAbilityType = new HashMap<>();
		registerCodes();
		registerCustomOrderNames();
	}

	/**
	 * Collects the order names the map's abilities invent: names in the order string fields (and in a Channel's base
	 * order field) that no built-in order has. The script resolves them to the id the ability itself answers to.
	 */
	private void registerCustomOrderNames() {
		for (final String key : new TreeSet<>(this.abilityData.keySet())) {
			final GameObject gameObject = this.abilityData.get(key);
			if (gameObject == null) {
				continue;
			}
			for (final String field : new String[] { "Order", "Orderon", "Orderoff", "Unorder" }) {
				final String named = gameObject.getField(field);
				if ((named != null) && OrderIdUtils.isNewerThan129(named.trim())) {
					this.newerOrderNames.add(named.trim().toLowerCase(Locale.ROOT));
				}
			}
			// Measured on 1.29: a name only the order string field of another ability gives (Serpent Ward's
			// "Serpentward") is no order; such an ability answers to its built-in order alone.
			if (!"ANcl".equals(gameObject.readSLKTag("code"))) {
				continue;
			}
			final List<String> names = new ArrayList<>();
			for (final String field : new String[] { "Order", "Orderon", "Orderoff", "Unorder" }) {
				names.add(OrderIdUtils.customOrderName(gameObject.getField(field)));
			}
			final int levels = Math.max(1, LevelFieldNames.abilityLevels(gameObject));
			for (int level = 1; level <= levels; level++) {
				names.add(OrderIdUtils.customOrderName(gameObject.getField(AbilityFields.DATA_F + level)));
			}
			final Set<Integer> ids = new HashSet<>();
			for (final String name : names) {
				if (name == null) {
					continue;
				}
				final int id = OrderIdUtils.customOrderId(name);
				final String known = this.customOrderIdToName.putIfAbsent(id, name);
				if ((known != null) && !known.equals(name)) {
					Log.warn("Order names " + known + " and " + name + " share the order id " + id);
					continue;
				}
				this.customOrderNameToId.put(name, id);
				ids.add(id);
			}
			if (!ids.isEmpty()) {
				this.aliasToCustomOrderIds.put(War3ID.fromString(key), ids);
			}
		}
	}

	/**
	 * The order id of an order name a script gives: the built-in id, or the id of a name a map ability invents, or 0.
	 * Measured on 1.29: the case does not matter, spaces and line ends do.
	 */
	public int getOrderId(final String orderString) {
		final int builtIn = OrderIdUtils.getOrderId(orderString);
		if ((builtIn != 0) && (OrderIdUtils.hasScriptName(builtIn)
				|| ((builtIn > OrderIdUtils.LAST_ORDER_ID_1_29)
						&& this.newerOrderNames.contains(orderString.toLowerCase(Locale.ROOT))))) {
			return builtIn;
		}
		final Integer custom = orderString == null ? null
				: this.customOrderNameToId.get(orderString.toLowerCase(Locale.ROOT));
		return custom == null ? 0 : custom;
	}

	public String getOrderString(final int orderId) {
		final String custom = this.customOrderIdToName.get(orderId);
		return custom != null ? custom : OrderIdUtils.getScriptString(orderId);
	}

	/** Whether the id is the id of a name that this ability's data gives (not built in). */
	public boolean isCustomOrderOf(final War3ID alias, final int orderId) {
		final Set<Integer> ids = this.aliasToCustomOrderIds.get(alias);
		return (ids != null) && ids.contains(orderId);
	}

	public boolean isCustomOrderId(final int orderId) {
		return this.customOrderIdToName.containsKey(orderId);
	}

	private void registerCodes() {
		// ----Human----
		// Paladin:
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AHhb"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityHolyLight(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AHds"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityDivineShield(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AHre"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityResurrect(handleId, alias)));
		// Archmage
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AHwe"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilitySummonWaterElemental(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AHbz"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityBlizzard(handleId, alias)));
//		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AHab"), new CAbilityTypeDefinitionSpellBase(
//				(handleId, alias) -> new CAbilityBrilliance(handleId, alias, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AHmt"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityMassTeleport(handleId, alias)));
		// Mountain King:
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AHtb"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityThunderBolt(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("ANfb"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityThunderBolt(handleId, alias, OrderIds.firebolt)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AHav"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityAvatar(handleId, alias)));

		// Blood Mage:
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AHdr"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilitySiphonMana(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("ANdr"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilitySiphonMana(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Apxf"), new CAbilityTypeDefinitionPhoenixFire());
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AHpx"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilitySummonPhoenix(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Afla"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityAreaDetection(handleId, alias, OrderIds.flare, true)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Acmg"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityControlMagic(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Aaab"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilitySunderingBlades(handleId, alias, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Asps"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilitySpellSteal(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Aclf"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityCloud(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AIta"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityAreaDetection(handleId, alias, OrderIds.itemareadetection, false)));

		// ----Orc----
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AOmi"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityMirrorImage(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AOvd"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityBigBadVoodoo(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AOfs"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityFarSight(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AOsf"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityFeralSpirit(handleId, alias)));
//		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AOcl"),
//				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityChainLightning(handleId, alias)));

		// Burrow:
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Abun"), new CAbilityTypeDefinitionCargoHoldBurrow());
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Astd"), new CAbilityTypeDefinitionStandDown());
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Abtl"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityBattleStations(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Aspi"),
				new com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.CAbilityTypeDefinitionSpikedBarricades());

		// Orc units
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Asal"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityPillage(handleId, alias, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Aens"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityEnsnare(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Alsh"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityLightningShield(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Aspl"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilitySpiritLink(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Aast"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityAncestralSpirit(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Auco"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityUnstableConcoction(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Adev"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityDevour(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Advc"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityDevourCargo(handleId, alias)));

		// ----Night Elf----
		// Keeper
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AEsf"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityStarfall(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AEfk"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityFanOfKnives(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AEtq"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityTranquility(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AEer"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityEntanglingRoots(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AEfn"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityForceOfNature(handleId, alias)));

		// Demon Hunter:
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AEim"), new CAbilityTypeDefinitionImmolation());
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AEmb"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityManaBurn(handleId, alias)));

		// Moon Priestess
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AEst"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilitySummonOwlScout(handleId, alias)));

		// Warden
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AEbl"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityBlink(handleId, alias)));

		// Night Elf units
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Acyc"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityCyclone(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Amfl"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityManaFlare(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Apsh"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityPhaseShift(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Aesn"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilitySentinel(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Agra"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityWarClub(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Adec"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityDecouple(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Ashm"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityShadowmeld(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Atau"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityTaunt(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Assk"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityHardenedSkin(handleId, alias, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AHss"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityHardenedSkin(handleId, alias, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Ault"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityUltravision(handleId, alias, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Atol"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityTreeOfLifeArt(handleId, alias, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Amgi"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityBouncingMissileFilter(handleId, alias, alias)));

		// Bonuses of items and heroes
		registerCastOnEvent("Aoas", CAbilityCastOnEvent.Event.ATTACK_HITS);
		registerCastOnEvent("Asas", CAbilityCastOnEvent.Event.SPELL_CAST);
		registerCastOnEvent("Atds", CAbilityCastOnEvent.Event.DAMAGE_TAKEN);
		registerUnitBonus("AIap", CAbilityUnitBonus.Data.POINTS_OR_SHARE, CUnitBonus.SPELL_DAMAGE, CUnitBonus.SPELL_DAMAGE_SHARE);
		registerUnitBonus("AIcr", CAbilityUnitBonus.Data.VALUE, CUnitBonus.COOLDOWN_SHARE, null);
		registerUnitBonus("AIlv", CAbilityUnitBonus.Data.VALUE, CUnitBonus.BAD_BUFF_TIME_SHARE, null);
		registerUnitBonus("AIme", CAbilityUnitBonus.Data.POINTS_OR_SHARE, CUnitBonus.MANA_COST, CUnitBonus.MANA_COST_SHARE);
		registerUnitBonus("AIsc", CAbilityUnitBonus.Data.TWO_VALUES, CUnitBonus.SPELL_CRITICAL_CHANCE, CUnitBonus.SPELL_CRITICAL_DAMAGE);
		registerUnitBonus("AIxr", CAbilityUnitBonus.Data.TWO_VALUES, CUnitBonus.ATTACK_CRITICAL_CHANCE, CUnitBonus.ATTACK_CRITICAL_DAMAGE);
		registerUnitBonus("AIss", CAbilityUnitBonus.Data.VALUE, CUnitBonus.SPELL_DAMAGE_TAKEN_SHARE, null);
		registerUnitBonus("AIsv", CAbilityUnitBonus.Data.VALUE, CUnitBonus.SPELL_LIFE_STEAL_SHARE, null);
		registerUnitBonus("AIvx", CAbilityUnitBonus.Data.VALUE, CUnitBonus.ATTACK_LIFE_STEAL_SHARE, null);
		registerUnitBonus("AHes", CAbilityUnitBonus.Data.VALUE, CUnitBonus.EVASION_SHARE, null);
		registerUnitBonus("Ahem", CAbilityUnitBonus.Data.FACTOR, CUnitBonus.HEALING_RECEIVED_SHARE, null);

		// ----Undead----
		// Lich
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AHcr"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.forsakenpaladin.CAbilityConsecration(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AHcl"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.forsakenpaladin.CAbilityCleansingFire(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("ANcp"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.forsakenpaladin.CAbilityRighteousFury(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AHas"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.forsakenpaladin.CAbilitySacredAura(handleId, War3ID.fromString("AHas"), alias)));
		// Heroes of the newest campaign
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AHch"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityDashStrike(handleId, alias, OrderIds.valiantcharge)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AUbr"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityDashStrike(handleId, alias, OrderIds.batteringram)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AHsw"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityConeStrike(handleId, alias, OrderIds.sweepingstrike, false)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AHpb"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityConeStrike(handleId, alias, OrderIds.holywrath, true)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AHhs"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityHeavyStrike(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AHic"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityEncourage(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AHbd"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityGuardStance(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AHwc"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityLendAbilities(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AHsf"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityHolyFire(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AHmc"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityMindControl(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AHsl"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilitySurgeOfHealing(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AUvg"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityLifeForPower(handleId, alias, OrderIds.grimconviction)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AUwf"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityMarkingShot(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AUla"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityTether(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AUdb"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityStackingStrikes(handleId, War3ID.fromString("AUdb"), alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Amda"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilitySpellWeakness(handleId, War3ID.fromString("Amda"), alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AUwc"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityLocustSwarm(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AHhr"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityEmpoweredAttack(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AHhc"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityChallenge(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AHgr"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityGrowingArmor(handleId, War3ID.fromString("AHgr"), alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AHgh"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityInspiringPresence(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AUdd"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityDeathAndDecay(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AUfn"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityFrostNova(handleId, alias)));
		// Crypt Lord
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AUls"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityLocustSwarm(handleId, alias)));
		// Death Knight
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AUa2"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityAnimateDead(handleId, alias)));
		// The same spell under its pre-Reforged code (1.29 data and older maps).
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AUan"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityAnimateDead(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AUdc"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityDeathCoil(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AUdp"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityDeathPact(handleId, alias)));

		// Light
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AUdr"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityDarkRitual(handleId, alias)));

		// Undead units
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Aweb"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityWeb(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Aams"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityAntiMagicShell(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Aps2"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityPossession(handleId, alias)));
		// The creeps' Possession and the research-locked Banshee one share the code "Apos": a cast time and no
		// channel, so the target changes hands at once.
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Apos"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityPossession(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Auns"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityUnsummon(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Aapl"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityDiseaseCloud(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Aatp"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityPrioritize(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Aabs"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityAbsorbMana(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Amtc"), new CAbilityTypeDefinitionCargoHoldCorpses());
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Amel"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityGetCorpse(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Amed"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityDropCorpses(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Aexh"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityExhumeCorpses(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Agyd"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityCreateCorpse(handleId, alias)));

		// Entangled Mine:
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Aenc"),
				new CAbilityTypeDefinitionCargoHoldEntangledMine());
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Aent"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityEntangleGoldMine(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Aegm"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityEntangledMine(handleId, alias, alias)));

		// Ancients:
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Aeat"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityEatTree(handleId, alias)));

		// Moon Well
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Ambt"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityMoonWell(handleId, alias)));
		// Items
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AIil"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityWandOfIllusion(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AIso"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilitySoulTrap(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AIha"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityItemAreaRestore(handleId, alias, OrderIds.itemhealaoe, true, false)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AImr"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityItemAreaRestore(handleId, alias,
						OrderIds.itemmanarestoreaoe, false, true)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AIra"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityItemAreaRestore(handleId, alias, OrderIds.itemrestoreaoe, true, true)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AItp"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityItemTownPortal(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AIan"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityAnimateDead(handleId, alias, OrderIds.itemanimatedead)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AIrs"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityResurrect(handleId, alias)));
		// ----Neutral----
		// Dark Ranger:
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("ANch"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityCharm(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AIco"), // Item Command
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityCharm(handleId, alias)));
		// Tinker
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("ANcs"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityClusterRockets(handleId, alias)));
		// Alchemist
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("ANhs"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityHealingSpray(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("ANab"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityAcidBomb(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("ANtm"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityTransmute(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("ANfy"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityFactory(handleId, alias, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("ANeg"), new CAbilityTypeDefinitionEngineeringUpgrade());
		for (final String talents : new String[] { "ATal", "AThg", "AThi", "AThl", "ATua", "ATug", "ATul" }) {
			this.codeToAbilityTypeDefinition.put(War3ID.fromString(talents), new CAbilityTypeDefinitionTalents());
		}
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("ANde"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityDemolish(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("ANsy"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityPocketFactory(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Asds"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityKaboom(handleId, alias)));

		// Mal'Ganis (SNdc is the same code with no casting time)
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("ANdc"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.malganis.CAbilityDarkConversion(
						handleId, alias)));

		// Beastmaster
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("ANsg"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilitySummonGrizzly(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("ANsq"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilitySummonQuilbeast(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("ANsw"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilitySummonHawk(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("ANst"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityStampede(handleId, alias)));

		// Pandaren Brewmaster
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("ANbf"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityBreathOfFire(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("ACbf"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityBreathOfFire(handleId, alias, true)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("ANdh"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityDrunkenHaze(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("ANef"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityStormEarthAndFire(handleId, alias)));

		// Naga Sea Witch
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("ANfl"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityForkedLightning(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("ANmo"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityMonsoon(handleId, alias)));

		// Archimonde (also Finger of Pain and the item version)
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("ANfd"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityFingerOfDeath(handleId, alias)));

		// Creeps
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("ACtb"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityHurlBoulder(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("ANpi"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityPermanentImmolation(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Apig"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityPermanentImmolation(handleId, alias)));

		// Creep and item abilities sharing the mechanics of other spells
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("ACdv"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityDevour(handleId, alias, OrderIds.creepdevour)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("ACad"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityAnimateDead(handleId, alias, OrderIds.creepanimatedead)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("ANrf"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityBlizzard(handleId, alias, OrderIds.rainoffire, CDamageType.FIRE)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AIcf"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityPermanentImmolation(handleId, alias, true)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Aste"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityItemManaSteal(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AIwb"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityItemWeb(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Aami"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityItemAntiMagicShell(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AIfl"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityItemFlag(handleId, alias)));
		for (final String flagCode : new String[] { "AIfe", "AIfm", "AIfn", "AIfo" }) {
			this.codeToAbilityTypeDefinition.put(War3ID.fromString(flagCode),
					new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityItemFlag(handleId, alias)));
		}
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Aret"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityItemRetrain(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AIpv"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityItemVampiricPotion(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("ANsa"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityItemStaffHome(handleId, alias, true)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("ANpr"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityItemStaffHome(handleId, alias, false)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Ablp"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityItemBlightPlacement(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AIrt"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityItemRecall(handleId, alias, OrderIds.itemrecall,
						AbilityFields.DATA_B, null)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AUds"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityItemRecall(handleId, alias, OrderIds.darksummoning,
						AbilityFields.DATA_C, AbilityFields.DATA_B)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Ashs"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityItemShadowSight(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AIgl"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityItemGlyph(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Aspb"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityItemSpellBook(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AIbl"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityItemTinyStructure(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AImo"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityItemMonsterLure(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AIrb"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityItemRebirth(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AIfa"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityAreaDetection(handleId, alias, OrderIds.itemflaregun, false)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AIda"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityItemAreaBuff(handleId, alias,
						OrderIds.itemdefenseaoe, NonStackingStatBuffType.DEF)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AIsa"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityItemAreaBuff(handleId, alias,
						OrderIds.itemspeed, NonStackingStatBuffType.MVSPDPCT)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AIsp"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityItemAreaBuff(handleId, alias,
						OrderIds.itemspeed, NonStackingStatBuffType.MVSPDPCT)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Adda"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityDeathDamage(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Amin"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityMine(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AAns"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityChargeGoldAndLumber(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("ANlm"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityLavaSpawn(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("ANmr"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityMindRot(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Andt"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityNeutralDetection(handleId, alias)));

//		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AHca"), new CAbilityTypeDefinitionColdArrows());
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Agld"), new CAbilityTypeDefinitionGoldMine());
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Agl2"), new CAbilityTypeDefinitionGoldMineOverlayed());
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Abgm"), new CAbilityTypeDefinitionBlightedGoldMine());
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Abli"), new CAbilityTypeDefinitionBlight());
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Aaha"), new CAbilityTypeDefinitionAcolyteHarvest());
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Artn"), new CAbilityTypeDefinitionReturnResources());
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Ahar"), new CAbilityTypeDefinitionHarvest());
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Awha"), new CAbilityTypeDefinitionWispHarvest());
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Ahrl"), new CAbilityTypeDefinitionHarvestLumber());
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("ANcl"), new CAbilityTypeDefinitionChannel());
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AUcs"), new CAbilityTypeDefinitionCarrionSwarmDummy());
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AInv"), new CAbilityTypeDefinitionInventory());
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Arep"), new CAbilityTypeDefinitionHumanRepair());
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Aren"), new CAbilityTypeDefinitionRepair());
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Arst"), new CAbilityTypeDefinitionRepair());
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Avul"), new CAbilityTypeDefinitionInvulnerable());
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Apit"), new CAbilityTypeDefinitionShopPurchaseItem());
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Aawa"), new CAbilityTypeDefinitionAwakenHero());
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Aneu"), new CAbilityTypeDefinitionNeutralBuilding());
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Aall"), new CAbilityTypeDefinitionShopSharing());
		// this.codeToAbilityTypeDefinition.put(War3ID.fromString("Acoi"), new
		// CAbilityTypeDefinitionCoupleInstant());
		this.codeToAbilityTypeDefinition.put(CAbilityItemHeal.CODE, new CAbilityTypeDefinitionItemHeal());
		this.codeToAbilityTypeDefinition.put(CAbilityItemManaRegain.CODE, new CAbilityTypeDefinitionItemManaRegain());
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AIat"), new CAbilityTypeDefinitionItemAttackBonus());
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AIab"), new CAbilityTypeDefinitionItemStatBonus());
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AIim"),
				new CAbilityTypeDefinitionItemPermanentStatGain());
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AIsm"),
				new CAbilityTypeDefinitionItemPermanentStatGain());
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AIam"),
				new CAbilityTypeDefinitionItemPermanentStatGain());
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AIxm"),
				new CAbilityTypeDefinitionItemPermanentStatGain());
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AIde"), new CAbilityTypeDefinitionItemDefenseBonus());
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AIml"), new CAbilityTypeDefinitionItemLifeBonus());
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AImm"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityItemManaBonus(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AIsi"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityItemSightBonus(handleId, alias, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AIfs"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityItemFigurineSummon(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AImi"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityItemPermanentLifeGain(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AIem"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityItemExperienceGain(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AIgo"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityItemChestOfGold(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AIlu"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityItemBundleOfLumber(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AIlm"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityItemLevelGain(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AEqu"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityEquipment(handleId, alias, alias)));
		for (final String backpack : new String[] { "AInx", "AIni" }) {
			this.codeToAbilityTypeDefinition.put(War3ID.fromString(backpack), new CAbilityTypeDefinitionSpellBase(
					(handleId, alias) -> new CAbilityBackpack(handleId, alias, alias)));
		}
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AIdg"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityItemRitualDagger(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("ATap"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityItemTalentPoint(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Acar"), new CAbilityTypeDefinitionCargoHold());
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Aloa"), new CAbilityTypeDefinitionLoad());
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Adro"), new CAbilityTypeDefinitionDrop());
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Adri"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityDropInstant(handleId, alias, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Aroo"), new CAbilityTypeDefinitionRoot());
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("ARal"), new CAbilityTypeDefinitionRally());
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Awrp"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityWayGate(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("AOww"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityWhirlWind(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Atdg"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityTornadoDamage(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Atsp"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityTornadoSpin(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Atwa"), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityTornadoWander(handleId, alias)));
		this.codeToAbilityTypeDefinition.put(War3ID.fromString("Awan"),
				new CAbilityTypeDefinitionSpellBase((handleId, alias) -> new CAbilityWander(handleId, alias)));

		Log.warn("========================================================================");
		Log.warn("Starting to load ability builder");
		Log.warn("========================================================================");


		try {
			final List<AbilityBuilderParser> inheritingAbilities = new ArrayList<>();
			final Map<String, AbilityBuilderParser> previousAbilityParsers = new HashMap<>();
			
			AbilityBuilderParserUtil.loadAbilityBuilderFiles(behavior -> {
				if (behavior.getType().equals(AbilityBuilderType.INHERIT)) {
					inheritingAbilities.add(behavior);
				} else if (behavior.getType().equals(AbilityBuilderType.TEMPLATE)) {
					for (AbilityBuilderDupe dupe : behavior.getIds()) {
						previousAbilityParsers.put(dupe.getId(), behavior);
						this.codeToAbilityTypeDefinition.put(War3ID.fromString(dupe.getId()),
								new CAbilityTypeDefinitionAbilityTemplateBuilder(behavior));
					}
				} else {
					for (AbilityBuilderDupe dupe : behavior.getIds()) {
						previousAbilityParsers.put(dupe.getId(), behavior);
						AbilityBuilderConfiguration config = new AbilityBuilderConfiguration(behavior, dupe);
						this.codeToAbilityTypeDefinition.put(War3ID.fromString(config.getId()),
								config.createDefinition());
					}
				}
			});
			
			
			int prevIter = 1;
			List<AbilityBuilderParser> loopInheritingAbilities = inheritingAbilities;
			while (loopInheritingAbilities.size() > 0) {
				List<AbilityBuilderParser> iter = loopInheritingAbilities;
				loopInheritingAbilities = new ArrayList<>();
				
				if (prevIter == 0) {
					for (AbilityBuilderParser parser : iter) {
						Log.error("Couldn't parse INHERIT ability due to no parent ability definition: " + parser.getIds().get(0).getId());
					}
					break;
				}
				prevIter = 0;
				
				for (AbilityBuilderParser parser : iter) {
					if (parser.getParentId() == null) {
						Log.error("Couldn't parse INHERIT ability due to missing parent ID: " + parser.getIds().get(0).getId());
						continue;
					}
					AbilityBuilderParser parent = previousAbilityParsers.get(parser.getParentId());
					if (parent != null) {
						parser.updateFromParent(parent);
						for (AbilityBuilderDupe dupe : parser.getIds()) {
							previousAbilityParsers.put(dupe.getId(), parser);
							AbilityBuilderConfiguration config = new AbilityBuilderConfiguration(parser, dupe);
							this.codeToAbilityTypeDefinition.put(War3ID.fromString(config.getId()),
									config.createDefinition());
							prevIter++;
						}
					} else {
						loopInheritingAbilities.add(parser);
					}
				}
			}
			
			if (this.abilityCompatibility != null && this.abilityCompatibility.size() > 0) {
				final List<AbilityBuilderParser> inheritingCompatAbilities = new ArrayList<>();
				boolean all = this.abilityCompatibility.contains("all");

				AbilityBuilderParserUtil.loadAbilityBuilderFiles(behavior -> {
					if (behavior.getType().equals(AbilityBuilderType.INHERIT)) {
						inheritingCompatAbilities.add(behavior);
					} else if (behavior.getType().equals(AbilityBuilderType.TEMPLATE)) {
						for (AbilityBuilderDupe dupe : behavior.getIds()) {
							if (all || this.abilityCompatibility.contains(dupe.getId())) {
								previousAbilityParsers.put(dupe.getId(), behavior);
								this.codeToAbilityTypeDefinition.put(War3ID.fromString(dupe.getId()),
										new CAbilityTypeDefinitionAbilityTemplateBuilder(behavior));
							}
						}
					} else {
						for (AbilityBuilderDupe dupe : behavior.getIds()) {
							if (all || this.abilityCompatibility.contains(dupe.getId())) {
								previousAbilityParsers.put(dupe.getId(), behavior);
								AbilityBuilderConfiguration config = new AbilityBuilderConfiguration(behavior, dupe);
								this.codeToAbilityTypeDefinition.put(War3ID.fromString(config.getId()),
										config.createDefinition());
							}
						}
					}
				}, "abilityBehaviors_compatibility");
				
				prevIter = 1;
				List<AbilityBuilderParser> loopInheritingCompatAbilities = inheritingCompatAbilities;
				while (loopInheritingCompatAbilities.size() > 0) {
					List<AbilityBuilderParser> iter = loopInheritingCompatAbilities;
					loopInheritingCompatAbilities = new ArrayList<>();
					
					if (prevIter == 0) {
						for (AbilityBuilderParser parser : iter) {
							Log.error("Couldn't parse INHERIT ability due to no parent ability definition: " + parser.getIds().get(0).getId());
						}
						break;
					}
					prevIter = 0;
					
					for (AbilityBuilderParser parser : iter) {
						if (parser.getParentId() == null) {
							Log.error("Couldn't parse INHERIT ability due to missing parent ID: " + parser.getIds().get(0).getId());
							continue;
						}
						AbilityBuilderParser parent = previousAbilityParsers.get(parser.getParentId());
						if (parent != null) {
							parser.updateFromParent(parent);
							for (AbilityBuilderDupe dupe : parser.getIds()) {
								if (all || this.abilityCompatibility.contains(dupe.getId())) {
									previousAbilityParsers.put(dupe.getId(), parser);
									AbilityBuilderConfiguration config = new AbilityBuilderConfiguration(parser, dupe);
									this.codeToAbilityTypeDefinition.put(War3ID.fromString(config.getId()),
											config.createDefinition());
									prevIter++;
								}
							}
						} else {
							loopInheritingCompatAbilities.add(parser);
						}
					}
				}
			}
		} catch (Exception e) {
			Log.error(e);
		}

		Log.warn("========================================================================");
		Log.warn("registered abilities");
		Log.warn("========================================================================");

	}

	public void registerJassType(final War3ID war3id, final CAbilityTypeJassDefinition whichAbilityType) {
		this.codeToAbilityTypeDefinition.put(war3id, whichAbilityType);
	}

	public void registerAbilityBuilderType(final War3ID war3id, final AbilityBuilderConfiguration configuration) {
		this.codeToAbilityTypeDefinition.put(war3id, configuration.createDefinition());
	}

	public GameObject getEditorData(final String id) {
		return this.abilityData.get(id);
	}

	private void registerCastOnEvent(final String code, final CAbilityCastOnEvent.Event event) {
		this.codeToAbilityTypeDefinition.put(War3ID.fromString(code), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityCastOnEvent(handleId, alias, event)));
	}

	private void registerUnitBonus(final String code, final CAbilityUnitBonus.Data data, final CUnitBonus first,
			final CUnitBonus second) {
		this.codeToAbilityTypeDefinition.put(War3ID.fromString(code), new CAbilityTypeDefinitionSpellBase(
				(handleId, alias) -> new CAbilityUnitBonus(handleId, alias, data, first, second)));
	}

	public CAbilityType<?> getAbilityType(final War3ID alias) {
		CAbilityType<?> abilityType = this.aliasToAbilityType.get(alias);
		if (abilityType == null) {
			final GameObject gameObject = this.abilityData.get(alias);
			if ((gameObject == null) || WarsmashConstants.isOutOfMapVersion(gameObject, this.mapGameVersion)) {
				return null;
			}
			final String codeSLKTag = gameObject.readSLKTag("code");
			if ((codeSLKTag == null) || (codeSLKTag.length() != 4)) {
				return null;
			}
			final War3ID code = War3ID.fromString(codeSLKTag);
			final CAbilityTypeDefinition abilityTypeDefinition = this.codeToAbilityTypeDefinition.get(code);
			if (abilityTypeDefinition != null) {
				abilityType = abilityTypeDefinition.createAbilityType(alias, gameObject);
				this.aliasToAbilityType.put(alias, abilityType);
			}
		}
		return abilityType;
	}

	/**
	 * The data's level count of an ability (the "levels" field), also for the engine's own abilities that have no
	 * ability type; -1 when the data does not know the rawcode.
	 */
	public int getLevelCount(final War3ID alias) {
		final CAbilityType<?> abilityType = getAbilityType(alias);
		if (abilityType != null) {
			return abilityType.getLevelCount();
		}
		final GameObject gameObject = this.abilityData.get(alias);
		if (gameObject == null) {
			return -1;
		}
		final String levels = gameObject.getField(AbilityFields.LEVELS);
		if ((levels == null) || levels.isEmpty()) {
			// A rawcode the data holds no ability row for (the production queue).
			return -1;
		}
		return LevelFieldNames.abilityLevels(gameObject);
	}

	/**
	 * A data row with no levels value and no behaviour of its own (Creep Sleep, the On Fire markers). Measured on
	 * 1.29: UnitAddAbility refuses them.
	 */
	public boolean isLevellessMarker(final War3ID alias) {
		final GameObject gameObject = this.abilityData.get(alias);
		if (gameObject == null) {
			return false;
		}
		if (gameObject.getFieldAsInteger(AbilityFields.LEVELS, 0) > 0) {
			return false;
		}
		final String code = gameObject.readSLKTag("code");
		final War3ID codeId = ((code == null) || (code.length() != 4)) ? alias : War3ID.fromString(code);
		return !this.codeToAbilityTypeDefinition.containsKey(codeId);
	}

	public int getHeroRequiredLevel(final CSimulation game, final War3ID alias, final int currentLevelOfAbility) {
		// TODO maybe use CAbilityType for this to avoid hashtable lookups and just do
		// fast symbol table resolution.
		// (i.e. like all other fields of CAbilityType). For now I didn't bother because
		// I wanted to just have this working.
		final GameObject mutableGameObject = this.abilityData.get(alias);
		int levelSkip = mutableGameObject.getFieldAsInteger(AbilityFields.REQUIRED_LEVEL_SKIP, 0);
		if (levelSkip == 0) {
			levelSkip = game.getGameplayConstants().getHeroAbilityLevelSkip();
		}
		final int baseRequiredLevel = mutableGameObject.getFieldAsInteger(AbilityFields.REQUIRED_LEVEL, 0);
		return baseRequiredLevel + (currentLevelOfAbility * levelSkip);
	}

	public CAbility createAbility(final War3ID abilityId, final int handleId) {
		final CAbilityType<?> abilityType = getAbilityType(abilityId);
		if (abilityType != null) {
			return abilityType.createAbility(handleId);
		}
		final GameObject gameObject = this.abilityData.get(abilityId);
		if (gameObject != null) {
			final int orderId = getOrderId(gameObject.getField("Order").trim());
			// Measured on 1.29: a buff spell that allows no targets takes a target order on its caster only; the
			// build and revive orders, which carry no buff, are not accepted that way.
			if ((orderId != 0) && !gameObject.getField(AbilityFields.BUFF + 1).isEmpty()
					&& CTargetType.parseTargetTypeSet(gameObject.getFieldAsList(AbilityFields.TARGETS_ALLOWED + 1))
							.isEmpty()) {
				return new CAbilityGenericSelfTargetOrder(abilityId, abilityId, handleId, orderId);
			}
		}
		return new CAbilityGenericDoNothing(abilityId, abilityId, handleId);
	}
}
