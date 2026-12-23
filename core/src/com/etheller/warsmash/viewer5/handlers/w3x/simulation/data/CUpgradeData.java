package com.etheller.warsmash.viewer5.handlers.w3x.simulation.data;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.units.ObjectData;
import com.etheller.warsmash.util.DataErrors;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CGameplayConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitTypeRequirement;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUpgradeType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CUpgradeClass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.upgrade.CUpgradeEffect;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.upgrade.CUpgradeEffectArmorType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.upgrade.CUpgradeEffectAttackDamage;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.upgrade.CUpgradeEffectAbilityDuration;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.upgrade.CUpgradeEffectAttackDice;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.upgrade.CUpgradeEffectAttackRange;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.upgrade.CUpgradeEffectAttackSpeed;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.upgrade.CUpgradeEffectAttackSpillDistance;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.upgrade.CUpgradeEffectAttackSpillRadius;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.upgrade.CUpgradeEffectAttackTargetCount;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.upgrade.CUpgradeEffectAuraData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.upgrade.CUpgradeEffectDefenseUpgradeBonus;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.upgrade.CUpgradeEffectEnableWeapons;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.upgrade.CUpgradeEffectHitPointRegen;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.upgrade.CUpgradeEffectHitPoints;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.upgrade.CUpgradeEffectHitPointsPcnt;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.upgrade.CUpgradeEffectLumberCapacity;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.upgrade.CUpgradeEffectManaPoints;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.upgrade.CUpgradeEffectManaPointsPcnt;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.upgrade.CUpgradeEffectManaRegen;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.upgrade.CUpgradeEffectMovementSpeed;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.upgrade.CUpgradeEffectMovementSpeedPcnt;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.upgrade.CUpgradeEffectSpellLevel;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.upgrade.CUpgradeEffectTechMaxAllowed;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.upgrade.CUpgradeEffectSpikedBarricades;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.upgrade.CUpgradeEffectThorns;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.upgrade.CUpgradeEffectUltravision;

public class CUpgradeData {
	private static final String APPLIES_TO_ALL_UNITS = "global"; // replaced from 'glob'
	private static final War3ID RAISE_DEAD = War3ID.fromString("Arai");
	private static final String CLASS = "class"; // replaced from 'gcls'
	private static final String GOLD_BASE = "goldbase"; // replaced from 'gglb'
	private static final String GOLD_INCREMENT = "goldmod"; // replaced from 'gglm'
	private static final String LEVELS = "maxlevel"; // replaced from 'glvl'
	private static final String LUMBER_BASE = "lumberbase"; // replaced from 'glmb'
	private static final String LUMBER_INCREMENT = "lumbermod"; // replaced from 'glmm'
	private static final String RACE = "race"; // replaced from 'grac'
	private static final String TIME_BASE = "timebase"; // replaced from 'gtib'
	private static final String TIME_INCREMENT = "timemod"; // replaced from 'gtim'
	private static final String TRANSFER_WITH_UNIT_OWNERSHIP = "inherit"; // replaced from 'ginh'
	private static final String REQUIREMENTS = "Requires"; // replaced from 'greq'
	private static final String REQUIREMENTS_LEVELS = "Requiresamount"; // replaced from 'grqc'
	private static final String NAME = "Name"; // replaced from 'gnam'

	private static final String[] EFFECT = { "effect1", "effect2", // replaced from 'gef1'
			"effect3", "effect4", }; // replaced from 'gef3'
	private static final String[] EFFECT_BASE = { "base1", "base2", // replaced from 'gba1'
			"base3", "base4", }; // replaced from 'gba3'
	private static final String[] EFFECT_MOD = { "mod1", "mod2", // replaced from 'gmo1'
			"mod3", "mod4", }; // replaced from 'gmo3'
	private static final String[] EFFECT_CODE = { "code1", "code2", // replaced from 'gco1'
			"code3", "code4", }; // replaced from 'gco3'

	private final CGameplayConstants gameplayConstants;
	private final ObjectData upgradeData;
	private final DataTable standardUpgradeEffectMeta;
	private final int mapGameVersion;
	private final Map<War3ID, CUpgradeType> idToType = new HashMap<>();
	private final Map<CUnitRace, Integer> raceToTotalLevels = new HashMap<>();
	private List<War3ID> idsForAllUnits;

	public CUpgradeData(final CGameplayConstants gameplayConstants, final ObjectData upgradeData,
			final DataTable standardUpgradeEffectMeta, final int mapGameVersion) {
		this.gameplayConstants = gameplayConstants;
		this.upgradeData = upgradeData;
		this.standardUpgradeEffectMeta = standardUpgradeEffectMeta;
		this.mapGameVersion = mapGameVersion;
	}

	/**
	 * The levels of all upgrades of a race together; the original game's tech percentage is the researched part of it.
	 */
	public int getTotalLevels(final CUnitRace race) {
		Integer total = this.raceToTotalLevels.get(race);
		if (total == null) {
			int sum = 0;
			for (final String id : this.upgradeData.keySet()) {
				final CUpgradeType type = getType(War3ID.fromString(id));
				if ((type != null) && (type.getUnitRace() == race)) {
					sum += type.getLevelCount();
				}
			}
			total = sum;
			this.raceToTotalLevels.put(race, total);
		}
		return total;
	}

	/** Every upgrade id of the data, in a fixed order. */
	public List<War3ID> getTypeIds() {
		final List<String> ids = new ArrayList<>(this.upgradeData.keySet());
		Collections.sort(ids);
		final List<War3ID> typeIds = new ArrayList<>(ids.size());
		for (final String id : ids) {
			if (id.length() == 4) {
				typeIds.add(War3ID.fromString(id));
			}
		}
		return typeIds;
	}

	/** The upgrades that apply to every unit of their player, also to one that does not list them, in a fixed order. */
	public List<War3ID> getIdsForAllUnits() {
		if (this.idsForAllUnits == null) {
			final List<War3ID> ids = new ArrayList<>();
			for (final War3ID typeId : getTypeIds()) {
				if (this.upgradeData.get(typeId).getFieldAsBoolean(APPLIES_TO_ALL_UNITS, 0)) {
					ids.add(typeId);
				}
			}
			this.idsForAllUnits = ids;
		}
		return this.idsForAllUnits;
	}

	public boolean isOutOfMapVersion(final War3ID typeId) {
		return WarsmashConstants.isOutOfMapVersion(this.upgradeData.get(typeId), this.mapGameVersion);
	}

	public CUpgradeType getType(final War3ID typeId) {
		final GameObject upgradeType = this.upgradeData.get(typeId);
		if ((upgradeType == null) || WarsmashConstants.isOutOfMapVersion(upgradeType, this.mapGameVersion)) {
			return null;
		}
		return getUpgradeTypeInstance(typeId, upgradeType);
	}

	private CUpgradeType getUpgradeTypeInstance(final War3ID typeId, final GameObject upgradeType) {
		CUpgradeType upgradeTypeInstance = this.idToType.get(typeId);
		if (upgradeTypeInstance == null) {
			final List<CUpgradeEffect> upgradeEffects = new ArrayList<>();
			for (int i = 0; i < EFFECT.length; i++) {
				final String effectMetaKey = EFFECT[i];
				final String effectBaseMetaKey = EFFECT_BASE[i];
				final String effectModMetaKey = EFFECT_MOD[i];
				final String effectCodeMetaKey = EFFECT_CODE[i];

				/* This effectId defines what type of benefit the upgrade will provide */
				final String effectIdString = upgradeType.getFieldAsString(effectMetaKey, 0);
				if (effectIdString.length() == 4) {
					final War3ID effectId = War3ID.fromString(effectIdString);
					// NOTE: maybe a string switch is not performant, if it's a problem maybe change
					// it later but the syntax is pretty nice and the calculation is cached and only
					// runs once per upgrade
					switch (effectId.toString()) {
					case "ratd":
						upgradeEffects
								.add(new CUpgradeEffectAttackDice(upgradeType.getFieldAsInteger(effectBaseMetaKey, 0),
										upgradeType.getFieldAsInteger(effectModMetaKey, 0)));
						break;
					case "rlev":
						final String spellIdField = upgradeType.getFieldAsString(effectCodeMetaKey, 0);
						if (spellIdField.length() == 4) {
							upgradeEffects.add(
									new CUpgradeEffectSpellLevel(upgradeType.getFieldAsInteger(effectBaseMetaKey, 0),
											upgradeType.getFieldAsInteger(effectModMetaKey, 0),
											War3ID.fromString(spellIdField)));
						}
						break;
					case "rhpx":
						upgradeEffects
								.add(new CUpgradeEffectHitPoints(upgradeType.getFieldAsInteger(effectBaseMetaKey, 0),
										upgradeType.getFieldAsInteger(effectModMetaKey, 0)));
						break;
					case "rmnx":
						upgradeEffects
								.add(new CUpgradeEffectManaPoints(upgradeType.getFieldAsInteger(effectBaseMetaKey, 0),
										upgradeType.getFieldAsInteger(effectModMetaKey, 0)));
						break;
					case "rmvx":
						upgradeEffects.add(
								new CUpgradeEffectMovementSpeed(upgradeType.getFieldAsInteger(effectBaseMetaKey, 0),
										upgradeType.getFieldAsInteger(effectModMetaKey, 0)));
						break;
					case "rmnr":
						upgradeEffects
								.add(new CUpgradeEffectManaRegen(upgradeType.getFieldAsFloat(effectBaseMetaKey, 0),
										upgradeType.getFieldAsFloat(effectModMetaKey, 0)));
						break;
					case "rhpo":
						upgradeEffects
								.add(new CUpgradeEffectHitPointsPcnt(upgradeType.getFieldAsFloat(effectBaseMetaKey, 0),
										upgradeType.getFieldAsFloat(effectModMetaKey, 0)));
						break;
					case "rman":
						upgradeEffects
								.add(new CUpgradeEffectManaPointsPcnt(upgradeType.getFieldAsFloat(effectBaseMetaKey, 0),
										upgradeType.getFieldAsFloat(effectModMetaKey, 0)));
						break;
					case "rmov":
						upgradeEffects.add(
								new CUpgradeEffectMovementSpeedPcnt(upgradeType.getFieldAsFloat(effectBaseMetaKey, 0),
										upgradeType.getFieldAsFloat(effectModMetaKey, 0)));
						break;
					case "ratx":
						upgradeEffects
								.add(new CUpgradeEffectAttackDamage(upgradeType.getFieldAsInteger(effectBaseMetaKey, 0),
										upgradeType.getFieldAsInteger(effectModMetaKey, 0)));
						break;
					case "ratr":
						upgradeEffects
								.add(new CUpgradeEffectAttackRange(upgradeType.getFieldAsInteger(effectBaseMetaKey, 0),
										upgradeType.getFieldAsInteger(effectModMetaKey, 0)));
						break;
					case "rats":
						upgradeEffects
								.add(new CUpgradeEffectAttackSpeed(upgradeType.getFieldAsFloat(effectBaseMetaKey, 0),
										upgradeType.getFieldAsFloat(effectModMetaKey, 0),
										typeId.asStringValue() + "," + effectMetaKey));
						break;
					case "rhpr":
						upgradeEffects
								.add(new CUpgradeEffectHitPointRegen(upgradeType.getFieldAsFloat(effectBaseMetaKey, 0),
										upgradeType.getFieldAsFloat(effectModMetaKey, 0)));
						break;
					case "rtma":
						upgradeEffects.add(
								new CUpgradeEffectTechMaxAllowed(upgradeType.getFieldAsInteger(effectBaseMetaKey, 0),
										War3ID.fromFieldValue(upgradeType.getFieldAsString(effectCodeMetaKey, 0))));
						break;
					case "rarm":
						upgradeEffects.add(new CUpgradeEffectDefenseUpgradeBonus());
						break;
					case "rspi":
						upgradeEffects.add(
								new CUpgradeEffectSpikedBarricades(upgradeType.getFieldAsFloat(effectBaseMetaKey, 0),
										upgradeType.getFieldAsFloat(effectModMetaKey, 0)));
						break;
					case "rspp":
						upgradeEffects.add(new CUpgradeEffectThorns(upgradeType.getFieldAsFloat(effectBaseMetaKey, 0),
								upgradeType.getFieldAsFloat(effectModMetaKey, 0), true, typeId.asStringValue()));
						break;
					case "rart":
						upgradeEffects
								.add(new CUpgradeEffectArmorType(Math.round(upgradeType.getFieldAsFloat(effectBaseMetaKey, 0))));
						break;
					case "renw":
						upgradeEffects.add(
								new CUpgradeEffectEnableWeapons(upgradeType.getFieldAsInteger(effectBaseMetaKey, 0)));
						break;
					case "rlum":
						upgradeEffects.add(new CUpgradeEffectLumberCapacity(upgradeType.getFieldAsInteger(effectBaseMetaKey, 0),
								upgradeType.getFieldAsInteger(effectModMetaKey, 0)));
						break;
					case "rasd":
						upgradeEffects.add(new CUpgradeEffectAttackSpillDistance(
								upgradeType.getFieldAsInteger(effectBaseMetaKey, 0),
								upgradeType.getFieldAsInteger(effectModMetaKey, 0)));
						break;
					case "rasr":
						upgradeEffects.add(new CUpgradeEffectAttackSpillRadius(
								upgradeType.getFieldAsInteger(effectBaseMetaKey, 0),
								upgradeType.getFieldAsInteger(effectModMetaKey, 0)));
						break;
					case "ratc":
						upgradeEffects.add(new CUpgradeEffectAttackTargetCount(
								upgradeType.getFieldAsInteger(effectBaseMetaKey, 0),
								upgradeType.getFieldAsInteger(effectModMetaKey, 0)));
						break;
					case "raud":
						final String auraIdField = upgradeType.getFieldAsString(effectCodeMetaKey, 0);
						if (auraIdField.length() == 4) {
							upgradeEffects.add(
									new CUpgradeEffectAuraData(upgradeType.getFieldAsFloat(effectBaseMetaKey, 0),
											upgradeType.getFieldAsFloat(effectModMetaKey, 0),
											War3ID.fromString(auraIdField)));
						}
						break;
					case "rrai":
						upgradeEffects.add(new CUpgradeEffectAbilityDuration(
								upgradeType.getFieldAsFloat(effectBaseMetaKey, 0),
								upgradeType.getFieldAsFloat(effectModMetaKey, 0), RAISE_DEAD));
						break;
					case "rauv":
						upgradeEffects.add(new CUpgradeEffectUltravision());
						break;
					default:
						// Many upgrades of a map share an effect: only the first is a line, the rest a count in the report.
						final int known = DataErrors.size();
						DataErrors.record(DataErrors.UNKNOWN_ID, "upgrade effect " + effectIdString);
						if (DataErrors.size() > known) {
							Log.warn("No such UpgradeEffect: " + effectIdString);
						}
						break;
					}
				}
				else {
					if (!"_".equals(effectIdString) && !effectIdString.isEmpty()) {
						Log.warn("Not 4 len: " + effectIdString);
					}
				}
			}

			final boolean appliesToAllUnits = upgradeType.getFieldAsBoolean(APPLIES_TO_ALL_UNITS, 0);

			final String classString = upgradeType.getFieldAsString(CLASS, 0);
			final CUpgradeClass upgradeClass = CUpgradeClass.parseUpgradeClass(classString);

			final int goldBase = upgradeType.getFieldAsInteger(GOLD_BASE, 0);
			final int goldIncrement = upgradeType.getFieldAsInteger(GOLD_INCREMENT, 0);

			final int levelCount = upgradeType.getFieldAsInteger(LEVELS, 0);

			final int lumberBase = upgradeType.getFieldAsInteger(LUMBER_BASE, 0);
			final int lumberIncrement = upgradeType.getFieldAsInteger(LUMBER_INCREMENT, 0);

			final String raceString = upgradeType.getFieldAsString(RACE, 0);
			final CUnitRace unitRace = CUnitRace.parseRace(raceString);

			final int timeBase = (int) Math
					.ceil(upgradeType.getFieldAsInteger(TIME_BASE, 0) * WarsmashConstants.GAME_SPEED_TIME_FACTOR);
			final int timeIncrement = (int) Math
					.ceil(upgradeType.getFieldAsInteger(TIME_INCREMENT, 0) * WarsmashConstants.GAME_SPEED_TIME_FACTOR);

			final boolean transferWithUnitOwnership = upgradeType.getFieldAsBoolean(TRANSFER_WITH_UNIT_OWNERSHIP, 0);

			final int storedLevels = storedLevelCount(upgradeType, levelCount);
			final List<CUpgradeType.UpgradeLevel> upgradeLevels = new ArrayList<>(storedLevels);
			for (int i = 0; i < storedLevels; i++) {
				String suffix = "";
				if (i > 0) {
					suffix = Integer.toString(i);
				}
				final List<String> requirementsTierString = upgradeType.getFieldAsList(REQUIREMENTS + suffix);
				final List<String> requirementsLevelsString = upgradeType.getFieldAsList(REQUIREMENTS_LEVELS + suffix);
				final List<CUnitTypeRequirement> tierRequirements = CUnitData.parseRequirements(requirementsTierString,
						requirementsLevelsString);
				final String levelName = upgradeType.getFieldAsString(NAME, i);
				upgradeLevels.add(new CUpgradeType.UpgradeLevel(levelName, tierRequirements));
			}

			upgradeTypeInstance = new CUpgradeType(typeId, upgradeEffects, appliesToAllUnits, upgradeClass, goldBase,
					goldIncrement, levelCount, lumberBase, lumberIncrement, unitRace, timeBase, timeIncrement,
					transferWithUnitOwnership, upgradeLevels);
			this.idToType.put(typeId, upgradeTypeInstance);
		}
		return upgradeTypeInstance;
	}

	/**
	 * Maps use upgrades of up to millions of levels as counters (DotA's maxlevel 9999999), while only the first few
	 * levels have their own Requires / Requiresamount / Name entries. Every level after those reads the same data, so
	 * one entry past them stands for the rest.
	 */
	private static int storedLevelCount(final GameObject upgradeType, final int levelCount) {
		int ownLevels = upgradeType.getFieldAsList(NAME).size();
		for (final String key : upgradeType.keySet()) {
			final int level = requirementsKeyLevel(key);
			if (level >= ownLevels) {
				ownLevels = level + 1;
			}
		}
		return Math.max(0, Math.min(levelCount, ownLevels + 1));
	}

	/**
	 * @return the level index of a Requires / Requiresamount key ("Requires" 0, "Requires2" 2), or -1 for another key
	 */
	private static int requirementsKeyLevel(final String key) {
		int prefix;
		if (key.regionMatches(true, 0, REQUIREMENTS_LEVELS, 0, REQUIREMENTS_LEVELS.length())) {
			prefix = REQUIREMENTS_LEVELS.length();
		}
		else if (key.regionMatches(true, 0, REQUIREMENTS, 0, REQUIREMENTS.length())) {
			prefix = REQUIREMENTS.length();
		}
		else {
			return -1;
		}
		final int digits = key.length() - prefix;
		if (digits == 0) {
			return 0;
		}
		if (digits > 9) {
			return -1;
		}
		int level = 0;
		for (int i = prefix; i < key.length(); i++) {
			final char c = key.charAt(i);
			if ((c < '0') || (c > '9')) {
				return -1;
			}
			level = (level * 10) + (c - '0');
		}
		return level;
	}

}
