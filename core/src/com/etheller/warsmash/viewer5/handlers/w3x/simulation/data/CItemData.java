package com.etheller.warsmash.viewer5.handlers.w3x.simulation.data;

import java.util.Locale;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.units.ObjectData;
import com.etheller.warsmash.units.StandardObjectData.WarcraftData;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItemType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitTypeRequirement;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.item.CEquipmentType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.item.CItemTag;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.item.CItemTypeJass;

public class CItemData {
	private static final String ABILITY_LIST = "abilList"; // replaced from 'iabi'
	private static final String COOLDOWN_GROUP = "cooldownID"; // replaced from 'icid'
	private static final String IGNORE_COOLDOWN = "ignoreCD"; // replaced from 'iicd'
	private static final String NUMBER_OF_CHARGES = "uses"; // replaced from 'iuse'
	private static final String ACTIVELY_USED = "usable"; // replaced from 'iusa'
	private static final String PERISHABLE = "perishable"; // replaced from 'iper'
	private static final String USE_AUTOMATICALLY_WHEN_ACQUIRED = "powerup"; // replaced from 'ipow'

	private static final String GOLD_COST = "goldcost"; // replaced from 'igol'
	private static final String LUMBER_COST = "lumbercost"; // replaced from 'ilum'
	private static final String STOCK_MAX = "stockMax"; // replaced from 'isto'
	private static final String STOCK_REPLENISH_INTERVAL = "stockRegen"; // replaced from 'istr'
	private static final String STOCK_START_DELAY = "stockStart"; // replaced from 'isst'
	private static final String STOCK_INITIAL = "stockInitial"; // replaced from 'isit'
	private static final String STACK_MAX = "stackMax"; // replaced from 'ista'
	private static final String MODEL_SCALE = "scale"; // replaced from 'isca'
	private static final String TINT_RED = "colorR"; // replaced from 'iclr'
	private static final String TINT_GREEN = "colorG"; // replaced from 'iclg'
	private static final String TINT_BLUE = "colorB"; // replaced from 'iclb'
	private static final String EQUIPMENT = "equipment";
	private static final String TAG = "tag";
	private static final String DEPENDENCY_EQUIVALENTS = "DependencyOr";

	private static final String HIT_POINTS = "HP"; // replaced from 'ihtp'
	private static final String ARMOR_TYPE = "armor"; // replaced from 'iarm'

	private static final String LEVEL = "Level"; // replaced from 'ilev'
	private static final String LEVEL_UNCLASSIFIED = "oldLevel"; // replaced from 'ilvo'
	private static final String PRIORITY = "prio"; // replaced from 'ipri'

	private static final String SELLABLE = "sellable"; // replaced from 'isel'
	private static final String PAWNABLE = "pawnable"; // replaced from 'ipaw'

	private static final String DROPPED_WHEN_CARRIER_DIES = "drop"; // replaced from 'idrp'
	private static final String CAN_BE_DROPPED = "droppable"; // replaced from 'idro'

	private static final String VALID_TARGET_FOR_TRANSFORMATION = "morph"; // replaced from 'imor'
	private static final String INCLUDE_AS_RANDOM_CHOICE = "pickRandom"; // replaced from 'iprn'

	private final Map<Integer, RandomItemSet> levelToRandomChoices = new HashMap<>();
	/** The items of every level, which scripts ask for as the level -1. */
	private final RandomItemSet randomChoicesOfEveryLevel = new RandomItemSet();
	private static final String CLASSIFICATION = "class"; // replaced from 'icla'

	private final Map<War3ID, CItemType> itemIdToItemType = new LinkedHashMap<>();
	private final Map<War3ID, CItemType> availableItemTypes = new HashMap<>();
	/** The types this map version hides that were created all the same: no random choice may come to include them. */
	private final Map<War3ID, CItemType> hiddenItemTypes = new HashMap<>();
	private final ObjectData itemData;
	private final int mapGameVersion;

	public CItemData(final ObjectData itemData, final int mapGameVersion) {
		this.itemData = itemData;
		this.mapGameVersion = mapGameVersion;
		// TODO the below is a bit hacky, but needed to build the list of random choices
		for (final String key : this.itemData.keySet()) {
			final GameObject mutableGameObject = this.itemData.get(key);
			if (!WarsmashConstants.isOutOfMapVersion(mutableGameObject, this.mapGameVersion)) {
				getItemTypeInstance(War3ID.fromString(key), mutableGameObject);
			}
		}
	}

	public CItem create(final CSimulation simulation, final War3ID typeId, final float x, final float y,
			final int handleId) {
		final GameObject itemType = this.itemData.get(typeId.asStringValue());
		final CItemType itemTypeInstance = getItemTypeInstance(typeId, itemType);

		return new CItem(handleId, x, y, itemTypeInstance.getMaxLife(), typeId, itemTypeInstance);
	}

	/** The row of the type in the item data, or null when they have none. */
	public GameObject getTypeData(final War3ID typeId) {
		return this.itemData.get(typeId.asStringValue());
	}

	public boolean isOutOfMapVersion(final War3ID typeId) {
		return WarsmashConstants.isOutOfMapVersion(this.itemData.get(typeId.asStringValue()), this.mapGameVersion);
	}

	public CItemType getItemType(final War3ID typeId) {
		// A shop asks for each item it sells every tick; the answer for a type in this map version does not change.
		final CItemType known = this.availableItemTypes.get(typeId);
		if (known != null) {
			return known;
		}
		final GameObject itemType = this.itemData.get(typeId.asStringValue());
		if ((itemType == null) || WarsmashConstants.isOutOfMapVersion(itemType, this.mapGameVersion)) {
			return null;
		}
		final CItemType instance = getItemTypeInstance(typeId, itemType);
		this.availableItemTypes.put(typeId, instance);
		return instance;
	}

	private CItemType getItemTypeInstance(final War3ID typeId, final GameObject itemType) {
		final boolean hidden = WarsmashConstants.isOutOfMapVersion(itemType, this.mapGameVersion);
		final Map<War3ID, CItemType> types = hidden ? this.hiddenItemTypes : this.itemIdToItemType;
		CItemType itemTypeInstance = types.get(typeId);
		if (itemTypeInstance == null) {
			final List<String> abilityListStringItems = itemType.getFieldAsList(ABILITY_LIST);
			final List<War3ID> abilityList = new ArrayList<>();
			for (final String abilityListStringItem : abilityListStringItems) {
				if (abilityListStringItem.length() == 4) {
					abilityList.add(War3ID.fromString(abilityListStringItem));
				}
			}

			final War3ID cooldownGroup;
			final String cooldownGroupString = itemType.getFieldAsString(COOLDOWN_GROUP, 0);
			if ((cooldownGroupString != null) && (cooldownGroupString.length() == 4)) {
				cooldownGroup = War3ID.fromString(cooldownGroupString);
			}
			else {
				cooldownGroup = null;
			}
			final boolean ignoreCooldown = itemType.getFieldAsBoolean(IGNORE_COOLDOWN, 0);
			final int numberOfCharges = itemType.getFieldAsInteger(NUMBER_OF_CHARGES, 0);
			final boolean activelyUsed = itemType.getFieldAsBoolean(ACTIVELY_USED, 0);
			final boolean perishable = itemType.getFieldAsBoolean(PERISHABLE, 0);
			final boolean useAutomaticallyWhenAcquired = itemType.getFieldAsBoolean(USE_AUTOMATICALLY_WHEN_ACQUIRED, 0);

			final int goldCost = itemType.getFieldAsInteger(GOLD_COST, 0);
			final int lumberCost = itemType.getFieldAsInteger(LUMBER_COST, 0);
			final int stockMax = itemType.getFieldAsInteger(STOCK_MAX, 0);
			final int stockReplenishInterval = itemType.getFieldAsInteger(STOCK_REPLENISH_INTERVAL, 0);
			final int stockStartDelay = itemType.getFieldAsInteger(STOCK_START_DELAY, 0);

			final int hitPoints = itemType.getFieldAsInteger(HIT_POINTS, 0);
			final String armorType = itemType.getFieldAsString(ARMOR_TYPE, 0);

			final int level = itemType.getFieldAsInteger(LEVEL, 0);
			final int levelUnclassified = itemType.getFieldAsInteger(LEVEL_UNCLASSIFIED, 0);
			final int priority = itemType.getFieldAsInteger(PRIORITY, 0);

			final boolean sellable = itemType.getFieldAsBoolean(SELLABLE, 0);
			final boolean pawnable = itemType.getFieldAsBoolean(PAWNABLE, 0);

			final boolean droppedWhenCarrierDies = itemType.getFieldAsBoolean(DROPPED_WHEN_CARRIER_DIES, 0);
			final boolean canBeDropped = itemType.getFieldAsBoolean(CAN_BE_DROPPED, 0);

			final boolean validTargetForTransformation = itemType.getFieldAsBoolean(VALID_TARGET_FOR_TRANSFORMATION, 0);
			final boolean includeAsRandomChoice = itemType.getFieldAsBoolean(INCLUDE_AS_RANDOM_CHOICE, 0);

			final String classificationString = itemType.getFieldAsString(CLASSIFICATION, 0);
			CItemTypeJass itemClass = CItemTypeJass.UNKNOWN;
			try {
				itemClass = CItemTypeJass.valueOf(classificationString.toUpperCase(Locale.ROOT));
			}
			catch (final Exception exc) {
				// do not bother to log this, means it didn't match constant (it's a user input)
			}

			final List<String> requirementsString = itemType.getFieldAsList(CUnitData.REQUIRES);
			final List<String> requirementsLevelsString = itemType.getFieldAsList(CUnitData.REQUIRES_AMOUNT);
			final List<CUnitTypeRequirement> requirements = CUnitData.parseRequirements(requirementsString,
					requirementsLevelsString);

			itemTypeInstance = new CItemType(typeId, abilityList, cooldownGroup, ignoreCooldown, numberOfCharges, activelyUsed,
					perishable, useAutomaticallyWhenAcquired, goldCost, lumberCost, stockMax, stockReplenishInterval,
					stockStartDelay, hitPoints, armorType, level, levelUnclassified, priority, sellable, pawnable,
					droppedWhenCarrierDies, canBeDropped, validTargetForTransformation, includeAsRandomChoice,
					itemClass, requirements);
			itemTypeInstance.setStockInitial(itemType.getFieldAsInteger(STOCK_INITIAL, 0));
			itemTypeInstance.setStackMax(itemType.getFieldAsInteger(STACK_MAX, 0));
			// what scripts read, so not the look a graphics package gives the item
			final GameObject shared = itemType.getClassic();
			itemTypeInstance.setTint(shared.getFieldAsInteger(TINT_RED, 0), shared.getFieldAsInteger(TINT_GREEN, 0),
					shared.getFieldAsInteger(TINT_BLUE, 0));
			itemTypeInstance.setModelScale(shared.getFieldAsFloat(MODEL_SCALE, 0));
			itemTypeInstance.setEquipmentType(CEquipmentType.fromName(itemType.getFieldAsString(EQUIPMENT, 0)));
			itemTypeInstance.setItemTag(CItemTag.fromName(itemType.getFieldAsString(TAG, 0)));
			types.put(typeId, itemTypeInstance);

			if (includeAsRandomChoice && !hidden) {
				RandomItemSet levelRandomChoices = this.levelToRandomChoices.get(level);
				if (levelRandomChoices == null) {
					levelRandomChoices = new RandomItemSet();
					this.levelToRandomChoices.put(level, levelRandomChoices);
				}
				for (final RandomItemSet choices : new RandomItemSet[] { levelRandomChoices,
						this.randomChoicesOfEveryLevel }) {
					for (final CItemTypeJass askedFor : new CItemTypeJass[] { itemClass, CItemTypeJass.ANY }) {
						choices.classificationToItems.computeIfAbsent(askedFor, key -> new ArrayList<>()).add(typeId);
					}
				}
				// ChooseRandomItem without a class picks by the old unclassified level (oldLevel).
				RandomItemSet levelUnclassifiedRandomChoices = this.levelToRandomChoices.get(levelUnclassified);
				if (levelUnclassifiedRandomChoices == null) {
					levelUnclassifiedRandomChoices = new RandomItemSet();
					this.levelToRandomChoices.put(levelUnclassified, levelUnclassifiedRandomChoices);
				}
				levelUnclassifiedRandomChoices.unclassifiedItems.add(typeId);
				this.randomChoicesOfEveryLevel.unclassifiedItems.add(typeId);
			}
		}
		return itemTypeInstance;
	}

	public War3ID chooseRandomItem(final int level, final Random seededRandom) {
		final RandomItemSet randomItemSet = this.levelToRandomChoices.get(level);
		// A level may hold only items whose old level is another one.
		if ((randomItemSet == null) || randomItemSet.unclassifiedItems.isEmpty()) {
			return null;
		}
		return randomItemSet.unclassifiedItems.get(seededRandom.nextInt(randomItemSet.unclassifiedItems.size()));
	}

	/**
	 * A random item of a class and level. Of the unknown class are all items, by their old unclassified level; the
	 * level -1 is every level.
	 */
	public War3ID chooseRandomItem(final CItemTypeJass itemClass, final int level, final Random seededRandom) {
		final RandomItemSet randomItemSet = level == -1 ? this.randomChoicesOfEveryLevel
				: this.levelToRandomChoices.get(level);
		if (randomItemSet == null) {
			Log.warn("chooseRandomItem: no item set: " + level);
			return null;
		}
		final List<War3ID> itemsOfClass = itemClass == CItemTypeJass.UNKNOWN ? randomItemSet.unclassifiedItems
				: randomItemSet.classificationToItems.get(itemClass);
		if ((itemsOfClass == null) || itemsOfClass.isEmpty()) {
			Log.warn(
					"chooseRandomItem: no items of class: " + itemsOfClass + " from " + itemClass + " " + level);
			return null;
		}
		return itemsOfClass.get(seededRandom.nextInt(itemsOfClass.size()));
	}

	/**
	 * A random item of a class and level that also matches an equipment type and a tag (ANY matches everything). A
	 * negative level takes every level. Items that are not marked for random picks are left out unless
	 * includeNonPickRandom, and items that are not valid targets for a transformation unless includeInvalidMorphs.
	 */
	public War3ID chooseRandomItem(final CItemTypeJass itemClass, final int level, final CEquipmentType equipment,
			final CItemTag tag, final boolean includeInvalidMorphs, final boolean includeNonPickRandom,
			final Random seededRandom) {
		final List<War3ID> candidates = new ArrayList<>();
		for (final CItemType type : this.itemIdToItemType.values()) {
			if (((itemClass != CItemTypeJass.ANY) && (type.getItemClass() != itemClass))
					|| ((level >= 0) && (type.getLevel() != level))
					|| ((equipment != CEquipmentType.ANY) && (type.getEquipmentType() != equipment))
					|| ((tag != CItemTag.ANY) && (type.getItemTag() != tag))
					|| (!includeNonPickRandom && !type.isIncludeAsRandomChoice())
					|| (!includeInvalidMorphs && !type.isValidTargetForTransformation())) {
				continue;
			}
			candidates.add(type.getTypeId());
		}
		if (candidates.isEmpty()) {
			return null;
		}
		return candidates.get(seededRandom.nextInt(candidates.size()));
	}

	private static final class RandomItemSet {
		private final List<War3ID> unclassifiedItems = new ArrayList<>();
		private final Map<CItemTypeJass, List<War3ID>> classificationToItems = new HashMap<>();
	}

	/**
	 * The item profile also holds the tech equivalents (TWN1, TWN2, TWN3, TALT) that neutral heroes require.
	 */
	public Map<War3ID, List<War3ID>> getTechEquivalents() {
		final Map<War3ID, List<War3ID>> techEquivalents = new HashMap<>();
		if (this.itemData instanceof WarcraftData) {
			final DataTable profile = ((WarcraftData) this.itemData).getTable("Profile");
			if (profile != null) {
				for (final String key : profile.keySet()) {
					final Element element = profile.get(key);
					if ((key.length() == 4) && (this.itemData.get(key) == null) && (element != null)
							&& element.hasField(DEPENDENCY_EQUIVALENTS)) {
						final List<War3ID> unitIds = CUnitData
								.parseIDList(element.getFieldAsList(DEPENDENCY_EQUIVALENTS));
						if (!unitIds.isEmpty()) {
							techEquivalents.put(War3ID.fromString(key), unitIds);
						}
					}
				}
			}
		}
		return techEquivalents;
	}

	/** The names of what the item profile holds that is no item, among them the tech equivalents ("HERO" too). */
	public Map<War3ID, String> getTechEquivalentNames() {
		final Map<War3ID, String> names = new HashMap<>();
		if (this.itemData instanceof WarcraftData) {
			final DataTable profile = ((WarcraftData) this.itemData).getTable("Profile");
			if (profile != null) {
				for (final String key : profile.keySet()) {
					final Element element = profile.get(key);
					if ((key.length() == 4) && (this.itemData.get(key) == null) && (element != null)
							&& !element.getField("Name").isEmpty()) {
						names.put(War3ID.fromString(key), element.getField("Name"));
					}
				}
			}
		}
		return names;
	}

	public Collection<CItemType> getAllItemTypes() {
		return this.itemIdToItemType.values();
	}
}
