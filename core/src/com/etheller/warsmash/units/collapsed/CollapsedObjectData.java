package com.etheller.warsmash.units.collapsed;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.units.LevelFieldNames;
import com.etheller.warsmash.units.ObjectData;
import com.etheller.warsmash.units.StandardObjectData.WarcraftData;
import com.etheller.warsmash.units.custom.Change;
import com.etheller.warsmash.units.custom.ObjectDataChangeEntry;
import com.etheller.warsmash.units.custom.War3ObjectDataChangeset;
import com.etheller.warsmash.units.manager.MutableObjectData.WorldEditorDataType;
import com.etheller.warsmash.util.DataErrors;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WorldEditStrings;

public class CollapsedObjectData {

	public static void apply(final WorldEditStrings worldEditStrings, final WorldEditorDataType worldEditorDataType,
			final ObjectData sourceSLKData, final ObjectData sourceSLKMetaData,
			final War3ObjectDataChangeset editorData) {
		apply(worldEditStrings, worldEditorDataType, sourceSLKData, sourceSLKMetaData, editorData, false);
	}

	/**
	 * @param mapAbilityData the map has its own Units\AbilityData.slk: it replaces the game's, and an empty cell of a
	 *                       row stays empty instead of taking the value of the row's base ability (DotA's Invoker
	 *                       orbs are Fan of Knives rows with no cost, cooldown or damage).
	 */
	public static void apply(final WorldEditStrings worldEditStrings, final WorldEditorDataType worldEditorDataType,
			final ObjectData sourceSLKData, final ObjectData sourceSLKMetaData,
			final War3ObjectDataChangeset editorData, final boolean mapAbilityData) {
		apply(worldEditStrings, worldEditorDataType, sourceSLKData, sourceSLKMetaData, editorData, mapAbilityData,
				false);
	}

	/**
	 * As {@link #apply}, letting go of the changes of each object once it has them: a big map's changes take more memory
	 * than the objects made of them.
	 */
	public static void applyAndRelease(final WorldEditStrings worldEditStrings,
			final WorldEditorDataType worldEditorDataType, final ObjectData sourceSLKData,
			final ObjectData sourceSLKMetaData, final War3ObjectDataChangeset editorData,
			final boolean mapAbilityData) {
		apply(worldEditStrings, worldEditorDataType, sourceSLKData, sourceSLKMetaData, editorData, mapAbilityData,
				true);
		editorData.reset();
	}

	private static void apply(final WorldEditStrings worldEditStrings, final WorldEditorDataType worldEditorDataType,
			final ObjectData sourceSLKData, final ObjectData sourceSLKMetaData,
			final War3ObjectDataChangeset editorData, final boolean mapAbilityData, final boolean release) {
		LevelColumns levelColumns = null;
		if (worldEditorDataType == WorldEditorDataType.ABILITIES) {
			for (final String originalKey : sourceSLKData.keySet()) {
				final GameObject originalObject = sourceSLKData.get(originalKey);
				final String code = originalObject.getFieldAsString("code", 0);
				if (code != null) {
					final GameObject codeObject = sourceSLKData.get(code);
					if ((codeObject != null) && mapAbilityData && (sourceSLKData instanceof WarcraftData)) {
						((WarcraftData) sourceSLKData).inheritTextsFrom(originalKey, code);
					}
					else if (codeObject != null) {
						sourceSLKData.inheritFrom(originalKey, code);
					}
				}
			}
			levelColumns = new LevelColumns(sourceSLKMetaData);
		}
		final Changer changer = new Changer(worldEditorDataType, sourceSLKMetaData, levelColumns);
		final Iterator<Map.Entry<War3ID, ObjectDataChangeEntry>> custom = editorData.getCustom().iterator();
		while (custom.hasNext()) {
			final ObjectDataChangeEntry unitChanges = custom.next().getValue();
			final String oldId = unitChanges.getOldId().asStringValue();
			final String newId = unitChanges.getNewId().asStringValue();
			if (sourceSLKData.get(oldId) == null) {
				changer.problem("there is no " + oldId + " to make it from"
						+ (editorData.getCustom().containsKey(unitChanges.getOldId()) ? " before it" : ""));
			}
			sourceSLKData.cloneUnit(oldId, newId);
			changer.change(newId, sourceSLKData.get(newId), unitChanges);
			if (release) {
				custom.remove();
			}
		}
		final Iterator<Map.Entry<War3ID, ObjectDataChangeEntry>> original = editorData.getOriginal().iterator();
		while (original.hasNext()) {
			final ObjectDataChangeEntry unitChanges = original.next().getValue();
			final String id = unitChanges.getOldId().asStringValue();
			changer.change(id, sourceSLKData.get(id), unitChanges);
			if (release) {
				original.remove();
			}
		}
		resolveStringReferencesInNames(worldEditStrings, sourceSLKData);
	}

	/** What the meta data say of a field, read once for all the objects that change it. */
	private static final class MetaField {
		private final String slk;
		private final int index;
		private final int repeatCount;
		private final String appendIndexMode;
		private final int data;
		private final String field;
		private final LevelFieldNames names;

		private MetaField(final GameObject metaData) {
			this.slk = metaData.getField("slk");
			this.index = metaData.getFieldValue("index");
			this.repeatCount = metaData.getFieldValue("repeat");
			this.appendIndexMode = metaData.getField("appendIndex");
			this.data = metaData.getFieldValue("data");
			this.field = this.data > 0 ? metaData.getField("field") + (char) ('A' + (this.data - 1))
					: metaData.getField("field");
			this.names = new LevelFieldNames(this.field, this.repeatCount >= 10);
		}

		private String nameOfLevel(final int level) {
			// the names of the usual levels are kept, a single far one would need a list up to it
			return level <= KEPT_LEVEL_NAMES ? this.names.get(level) : levelKey(this.field, level, this.repeatCount);
		}
	}

	private static final int KEPT_LEVEL_NAMES = 100;
	/** No map has an ability of so many levels; the lists of a damaged file's level would not fit in memory. */
	private static final int HIGHEST_LEVEL = 1 << 20;
	/** How many levels the standard ability table has columns for. */
	private static final int STANDARD_COLUMNS = 4;
	private static final War3ID LEVELS = War3ID.fromString("alev");
	/** The data fields of an ability are DataA to DataI. */
	private static final int LAST_DATA_POINTER = 9;

	/** Lays the changes of one object after the other over the tables, and names each object with bad ones once. */
	private static final class Changer {
		private final WorldEditorDataType type;
		private final ObjectData metaData;
		private final LevelColumns levelColumns;
		private final Map<War3ID, MetaField> metaFields = new HashMap<>();
		private final List<String> problems = new ArrayList<>();

		private Changer(final WorldEditorDataType type, final ObjectData metaData, final LevelColumns levelColumns) {
			this.type = type;
			this.metaData = metaData;
			this.levelColumns = levelColumns;
		}

		private void problem(final String problem) {
			this.problems.add(problem);
		}

		private MetaField metaField(final War3ID id) {
			final MetaField known = this.metaFields.get(id);
			if (known != null) {
				return known;
			}
			final GameObject row = this.metaData.get(id.asStringValue());
			if (row == null) {
				return null;
			}
			final MetaField field = new MetaField(row);
			this.metaFields.put(id, field);
			return field;
		}

		private void change(final String id, final GameObject gameObject, final ObjectDataChangeEntry entry) {
			if (gameObject == null) {
				problem("there is no such object");
			}
			else {
				// Read before the changes: a custom object is still its standard one here, and so is a standard one.
				final Map<Column, List<String>> standard = (this.levelColumns != null)
						&& mayPassStandardLevels(gameObject, entry) ? this.levelColumns.lastStandard(gameObject) : null;
				for (final Map.Entry<War3ID, List<Change>> changes : entry.getChanges()) {
					final MetaField field = metaField(changes.getKey());
					if (field == null) {
						DataErrors.record(DataErrors.BAD_ENTRY, "meta data field " + changes.getKey());
						problem("unknown field " + changes.getKey());
						continue;
					}
					applyChange(gameObject, changes.getKey(), changes.getValue(), field);
				}
				if (this.levelColumns != null) {
					this.levelColumns.carryLastLevel(gameObject, standard);
				}
			}
			if (!this.problems.isEmpty()) {
				final String object = "object data " + this.type + " " + id;
				DataErrors.report(DataErrors.BAD_ENTRY, object, object + ": " + String.join(", ", this.problems));
				this.problems.clear();
			}
		}

		private static boolean mayPassStandardLevels(final GameObject ability, final ObjectDataChangeEntry entry) {
			if (LevelFieldNames.abilityLevels(ability) > STANDARD_COLUMNS) {
				return true;
			}
			for (final Map.Entry<War3ID, List<Change>> changes : entry.getChanges()) {
				if (LEVELS.equals(changes.getKey())) {
					return true;
				}
			}
			return false;
		}

		private void applyChange(final GameObject gameObject, final War3ID fieldId, final List<Change> changes,
				final MetaField meta) {
			final String slk = meta.slk;
			final int repeatCount = meta.repeatCount;
			for (final Change change : changes) {
				int level = change.getLevel();
				int index = meta.index;
				String metaDataName = meta.field;
				// Measured on 1.29: a change of a Data A-F field only applies when its data pointer names that field.
				if ((meta.data > 0) && (change.getDataptr() != meta.data)) {
					if ((change.getDataptr() < 0) || (change.getDataptr() > LAST_DATA_POINTER)) {
						problem("field " + fieldId + " with the data pointer " + change.getDataptr());
					}
					continue;
				}
				if (repeatCount > 0) {
					if ((level < 0) || (level > HIGHEST_LEVEL)) {
						problem("field " + fieldId + " of level " + level);
						continue;
					}
					switch (meta.appendIndexMode) {
					case "0": {
						index = level - 1;
						break;
					}
					case "1": {
						final int upgradeExtensionLevel = level - 1;
						if (upgradeExtensionLevel > 0) {
							metaDataName += Integer.toString(upgradeExtensionLevel);
						}
						break;
					}
					default:
					case "": {
						if ((index == -1) || (repeatCount >= 10)) {
							if (level == 0) {
								level = 1;
							}
							metaDataName = meta.nameOfLevel(level);
						}
						else {
							index = level - 1;
						}
						break;
					}
					}
				}
				if (index < -1) {
					problem("field " + fieldId + " of level " + level);
					continue;
				}
				if ((this.levelColumns != null) && (change.getVartype() == War3ObjectDataChangeset.VAR_TYPE_INT)
						&& (change.getLongval() > HIGHEST_LEVEL) && "levels".equals(metaDataName)) {
					problem(change.getLongval() + " levels");
					continue;
				}
				final String slkKey = metaDataName;
				if ((this.levelColumns != null) && "Profile".equals(slk) && (index >= 0)) {
					if (repeatCount > 0) {
						repeatLast(gameObject, slk, slkKey, index);
					}
					else if ((change.getVartype() == War3ObjectDataChangeset.VAR_TYPE_STRING)
							&& !this.levelColumns.partFields.contains(slkKey)) {
						// The map's text alone is the list, also when it is empty; nothing of the standard one is left.
						gameObject.clearFieldList(slk, slkKey);
					}
				}
				setValue(gameObject, slk, slkKey, index, change);
			}
		}
	}

	private static void setValue(final GameObject gameObject, final String slk, final String slkKey, final int index,
			final Change change) {
		switch (change.getVartype()) {
		case War3ObjectDataChangeset.VAR_TYPE_BOOLEAN:
		case War3ObjectDataChangeset.VAR_TYPE_INT: {
			gameObject.setField(slk, slkKey, Integer.toString(change.getLongval()), index);
			break;
		}
		case War3ObjectDataChangeset.VAR_TYPE_REAL:
		case War3ObjectDataChangeset.VAR_TYPE_UNREAL: {
			gameObject.setField(slk, slkKey, Float.toString(change.getRealval()), index);
			break;
		}
		case War3ObjectDataChangeset.VAR_TYPE_STRING: {
			final String fieldValue = change.getStrval();
			if (index == -1) {
				gameObject.clearFieldList(slk, slkKey);
				final int indexOfComma = fieldValue.indexOf(",");
				if (indexOfComma != -1) {
					final String[] splitLine = fieldValue.split(",");
					for (int splitChunkId = 0; splitChunkId < splitLine.length; splitChunkId++) {
						gameObject.setField(slk, slkKey, splitLine[splitChunkId], splitChunkId);
					}
				}
				else {
					gameObject.setField(slk, slkKey, fieldValue, index);
				}
			}
			else {
				gameObject.setField(slk, slkKey, fieldValue, index);
			}
			break;
		}
		default:
			throw new IllegalStateException("Unsupported type: " + change.getVartype());
		}
	}

	/**
	 * A level the map skips on its way to a later one reads the last text there is, like the levels after the end of
	 * the list.
	 */
	private static void repeatLast(final GameObject gameObject, final String slk, final String field,
			final int end) {
		final List<String> texts = gameObject.getFieldAsList(field);
		if ((texts == null) || texts.isEmpty()) {
			return;
		}
		final String last = texts.get(texts.size() - 1);
		gameObject.setFieldRange(slk, field, last, texts.size(), end);
	}

	/**
	 * A level above the fourth that a map does not write reads the standard ability's fourth column. Where the standard
	 * ability has nothing there, the levels after the last one that has a value take that value (the area and targets
	 * of a level 16 stomp whose levels 4 and 5 are the last the map wrote), instead of reading 0 and no targets.
	 */
	private static final class LevelColumns {
		private final Map<String, Column> columns = new LinkedHashMap<>();
		/** The lists whose elements are fields of their own, like the two halves of a button position. */
		private final Set<String> partFields = new HashSet<>();

		private LevelColumns(final ObjectData metaData) {
			for (final String metaKey : metaData.keySet()) {
				final GameObject metaDataField = metaData.get(metaKey);
				final int repeatCount = metaDataField.getFieldValue("repeat");
				if ((repeatCount <= 0) && (metaDataField.getFieldValue("index") > 0)) {
					this.partFields.add(metaDataField.getField("field"));
				}
				if ((repeatCount <= 0) || !metaDataField.getField("appendIndex").isEmpty()
						|| ((metaDataField.getFieldValue("index") != -1) && (repeatCount < 10))) {
					continue;
				}
				final int data = metaDataField.getFieldValue("data");
				String name = metaDataField.getField("field");
				if (data > 0) {
					name += (char) ('A' + (data - 1));
				}
				// Many abilities name the same data column in their own way.
				final String firstLevel = levelKey(name, 1, repeatCount);
				if (!this.columns.containsKey(firstLevel)) {
					this.columns.put(firstLevel, new Column(metaDataField.getField("slk"), name, repeatCount));
				}
			}
		}

		/** The fourth column of the data fields, those where it is the last one that has a value. */
		private Map<Column, List<String>> lastStandard(final GameObject ability) {
			final Map<Column, List<String>> values = new HashMap<>();
			for (final Column column : this.columns.values()) {
				if ("Profile".equals(column.slk)) {
					continue;
				}
				final String last = ability.getField(column.names.get(STANDARD_COLUMNS));
				if (!last.isEmpty() && !"-".equals(last) && !"_".equals(last)
						&& ability.getField(column.names.get(STANDARD_COLUMNS + 1)).isEmpty()) {
					values.put(column, new ArrayList<>(ability.getFieldAsList(column.names.get(STANDARD_COLUMNS))));
				}
			}
			return values;
		}

		private void carryLastLevel(final GameObject ability, final Map<Column, List<String>> standard) {
			final int levels = LevelFieldNames.abilityLevels(ability);
			if (levels < 2) {
				return;
			}
			final int highest = ability.getHighestNamedLevel();
			for (final Column column : this.columns.values()) {
				final List<String> values = standard == null ? null : standard.get(column);
				if (values != null) {
					for (int level = STANDARD_COLUMNS + 1; level <= levels; level++) {
						final String field = column.names.get(level);
						if (ability.getField(field).isEmpty()) {
							ability.clearFieldList(column.slk, field);
							for (int k = 0; k < values.size(); k++) {
								ability.setField(column.slk, field, values.get(k), k);
							}
						}
					}
					// Every level above the fourth has its value now.
					continue;
				}
				ability.carryLastLevel(column.slk, column.names, levels, highest);
			}
		}
	}

	private static final class Column {
		private final String slk;
		private final LevelFieldNames names;

		private Column(final String slk, final String name, final int repeatCount) {
			this.slk = slk;
			this.names = new LevelFieldNames(name, repeatCount >= 10);
		}
	}

	private static String levelKey(final String name, final int level, final int repeatCount) {
		return (repeatCount >= 10) && (level >= 0) && (level < 10) ? name + '0' + level : name + level;
	}

	private static void resolveStringReferencesInNames(final WorldEditStrings worldEditStrings,
			final ObjectData sourceSLKData) {
		for (final String key : sourceSLKData.keySet()) {
			final GameObject gameObject = sourceSLKData.get(key);
			String name = gameObject.getField("Name");
			final String suffix = gameObject.getField("EditorSuffix");
			if (name.startsWith("WESTRING")) {
				if (!name.contains(" ")) {
					name = worldEditStrings.getString(name);
				}
				else {
					final String[] names = name.split(" ");
					name = "";
					for (final String subName : names) {
						if (name.length() > 0) {
							name += " ";
						}
						if (subName.startsWith("WESTRING")) {
							name += worldEditStrings.getString(subName);
						}
						else {
							name += subName;
						}
					}
				}
				if (name.startsWith("\"") && name.endsWith("\"")) {
					name = name.substring(1, name.length() - 1);
				}
				gameObject.setField("Name", name);
			}
			if (suffix.startsWith("WESTRING")) {
				gameObject.setField("EditorSuffix", worldEditStrings.getString(suffix));
			}
		}
	}
}
