package com.etheller.warsmash.units;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.GraphicsSet;
import com.etheller.warsmash.util.SafeParse;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.util.WorldEditStrings;

public class StandardObjectData {
	private static final String[] CLASSIC_QUALITIES = { "sd" };
	private static final String[] CLASSIC_FALLBACK_QUALITIES = { "de" };
	/**
	 * The skin fields a graphics package changes that only change how things look. The simulation keeps the Classic
	 * values of the others (missile launch and impact heights, variation counts), so a game plays the same with any
	 * graphics. The icons show the units and spells, so they follow the graphics, not the interface.
	 */
	private static final Set<String> GRAPHICS_FIELDS = new HashSet<>(Arrays.asList("file", "fileVerFlags",
			"portrait", "modelScale", "scale", "legacyScale", "selZ", "walk", "run", "blend", "red", "green", "blue",
			"unitSound", "defScale", "minScale", "maxScale", "texFile", "texID", "portraitmodel", "lightweight",
			"selSize", "colorR", "colorG", "colorB", "Casterart", "Targetart", "Specialart", "Effectart",
			"projectileVisOffsetX", "projectileVisOffsetY", "Art", "Researchart"));
	private static final String[] UNIT_TEXT_FILES = { "Units\\CampaignUnitFunc.txt", "Units\\CampaignUnitStrings.txt",
			"Units\\HumanUnitFunc.txt", "Units\\HumanUnitStrings.txt", "Units\\NeutralUnitFunc.txt",
			"Units\\NeutralUnitStrings.txt", "Units\\NightElfUnitFunc.txt", "Units\\NightElfUnitStrings.txt",
			"Units\\OrcUnitFunc.txt", "Units\\OrcUnitStrings.txt", "Units\\UndeadUnitFunc.txt",
			"Units\\UndeadUnitStrings.txt" };
	private static final String[] ABILITY_TEXT_FILES = { "Units\\CampaignAbilityFunc.txt",
			"Units\\CampaignAbilityStrings.txt", "Units\\CommonAbilityFunc.txt", "Units\\CommonAbilityStrings.txt",
			"Units\\HumanAbilityFunc.txt", "Units\\HumanAbilityStrings.txt", "Units\\NeutralAbilityFunc.txt",
			"Units\\NeutralAbilityStrings.txt", "Units\\NightElfAbilityFunc.txt", "Units\\NightElfAbilityStrings.txt",
			"Units\\OrcAbilityFunc.txt", "Units\\OrcAbilityStrings.txt", "Units\\UndeadAbilityFunc.txt",
			"Units\\UndeadAbilityStrings.txt", "Units\\ItemAbilityFunc.txt", "Units\\ItemAbilityStrings.txt" };
	private static final String[] ITEM_TEXT_FILES = { "Units\\ItemFunc.txt", "Units\\ItemStrings.txt" };
	private static final String[] UPGRADE_TEXT_FILES = { "Units\\CampaignUpgradeFunc.txt",
			"Units\\CampaignUpgradeStrings.txt", "Units\\HumanUpgradeFunc.txt", "Units\\HumanUpgradeStrings.txt",
			"Units\\NeutralUpgradeFunc.txt", "Units\\NeutralUpgradeStrings.txt", "Units\\NightElfUpgradeFunc.txt",
			"Units\\NightElfUpgradeStrings.txt", "Units\\OrcUpgradeFunc.txt", "Units\\OrcUpgradeStrings.txt",
			"Units\\UndeadUpgradeFunc.txt", "Units\\UndeadUpgradeStrings.txt" };
	private WorldEditStrings worldEditStrings;
	private DataSource source;
	private final GraphicsSet graphics;
	/** The map's own files, or null when the data are not read for a map. */
	private final DataSource mapFiles;
	/** The tables whose version in the map was damaged. */
	private final Set<String> leftOut = new HashSet<>();
	/** The ability text files as read, until the second table made from them takes it. */
	private DataTable abilityTexts;

	public StandardObjectData(final DataSource dataSource) {
		this(dataSource, GraphicsSet.CLASSIC);
	}

	public StandardObjectData(final DataSource dataSource, final GraphicsSet graphics) {
		this(dataSource, graphics, null);
	}

	/**
	 * @param mapFiles the files of the map the data source has over the game data, or null
	 */
	public StandardObjectData(final DataSource dataSource, final GraphicsSet graphics, final DataSource mapFiles) {
		this.source = dataSource;
		this.worldEditStrings = new WorldEditStrings(dataSource);
		this.graphics = graphics;
		this.mapFiles = mapFiles;
	}

	private void readTable(final DataTable table, final String path) throws IOException {
		if (!table.readSLK(this.source, path)) {
			this.leftOut.add(path);
		}
	}

	/** Whether the map's own table of the path was damaged, so that the game's was read; known once it was read. */
	public boolean isLeftOut(final String path) {
		return this.leftOut.contains(path);
	}

	/**
	 * The skin files of 2.0 and later data repeat fields of the tables (the model, scale and colours of a unit, the
	 * art of a destructable, the hero and minimap flags of a unit) and are read over them. A map made for earlier data
	 * replaces a table or a text file with its own copy that still has those fields; the cells in which it differs
	 * from the game's skin win, as the changes of its object data do. Where it repeats the skin's value, the skin's
	 * graphics quality still applies.
	 *
	 * @param target    the table the skins were read into
	 * @param skinPaths the skin files read into the target
	 * @param tables    pairs of the path of a table or text file and the table as read (null to read it again from
	 *                  the data)
	 */
	private void keepMapCells(final DataTable target, final String[] skinPaths, final Object... tables)
			throws IOException {
		if (this.mapFiles == null) {
			return;
		}
		DataTable skin = null;
		for (final String skinPath : skinPaths) {
			// A map with a skin file of its own made its tables and that file together.
			if (this.source.has(skinPath) && !this.mapFiles.has(skinPath)) {
				if (skin == null) {
					skin = new DataTable(this.worldEditStrings);
				}
				skin.readTXT(this.source.getResourceAsStream(skinPath), true);
			}
		}
		if (skin == null) {
			return;
		}
		// a field the skin gives per graphics quality only (modelScale:sd) is the same field in the map's table
		skin.applyQualitySuffixes(CLASSIC_QUALITIES, CLASSIC_FALLBACK_QUALITIES);
		for (int i = 0; i < tables.length; i += 2) {
			final String path = (String) tables[i];
			if (!this.mapFiles.has(path) || this.leftOut.contains(path)) {
				continue;
			}
			DataTable mapTable = (DataTable) tables[i + 1];
			if (mapTable == null) {
				mapTable = new DataTable(this.worldEditStrings);
				if (path.toLowerCase(Locale.ROOT).endsWith(".txt")) {
					mapTable.readTXT(this.source.getResourceAsStream(path), true);
				}
				else {
					readTable(mapTable, path);
				}
			}
			final Set<String> mapIds = mapTable.keySet();
			for (final String id : mapIds) {
				final Element skinEntry = ownRow(skin, id, mapIds);
				final Element entry = ownRow(target, id, mapIds);
				if ((skinEntry == null) || (entry == null)) {
					continue;
				}
				final Element row = mapTable.get(id);
				for (final String field : row.keySet()) {
					if (skinEntry.hasField(field) && row.hasFieldValue(field)
							&& !sameValue(row.getField(field), skinEntry.getField(field))) {
						entry.setField(field, row.getFieldAsList(field));
					}
				}
			}
		}
	}

	/** The row of an object, null where only one of another of the ids, differing in case, is there. */
	private static Element ownRow(final DataTable table, final String id, final Set<String> ids) {
		final Element row = table.get(id);
		return (row != null) && !row.getId().equals(id) && ids.contains(row.getId()) ? null : row;
	}

	/** The text files read into a profile table, with no table of their own to pass on. */
	private static Object[] textFiles(final String... paths) {
		final Object[] tables = new Object[paths.length * 2];
		for (int i = 0; i < paths.length; i++) {
			tables[i * 2] = paths[i];
		}
		return tables;
	}

	/**
	 * The game reads every Func and Strings file into one profile, whichever kind of object a section is for; a map
	 * may keep its item or unit texts in any of the files it ships (DotA 6.90 has its item names and icons in
	 * OrcAbilityStrings.txt and empties ItemFunc.txt). The sections of the map's other text files fill the fields an
	 * object of the table does not have yet, so that its icon and texts are there.
	 *
	 * @param profile the text table of one kind of object
	 * @param ids     the rawcodes of that kind of object
	 * @param ownPaths the text files the profile was read from
	 */
	private void fillFromMapTextFiles(final DataTable profile, final Set<String> ids, final String[] ownPaths)
			throws IOException {
		if (this.mapFiles == null) {
			return;
		}
		final Set<String> own = new HashSet<>(Arrays.asList(ownPaths));
		for (final String[] group : new String[][] { ITEM_TEXT_FILES, UNIT_TEXT_FILES, ABILITY_TEXT_FILES,
				UPGRADE_TEXT_FILES }) {
			for (final String path : group) {
				if (own.contains(path) || !this.mapFiles.has(path)) {
					continue;
				}
				final InputStream stream = this.source.getResourceAsStream(path);
				if (stream == null) {
					continue;
				}
				final DataTable foreign = new DataTable(this.worldEditStrings);
				foreign.readTXT(stream, true);
				for (final String id : foreign.keySet()) {
					if (!ids.contains(id)) {
						continue;
					}
					final Element from = foreign.get(id);
					Element into = ownRow(profile, id, ids);
					if (into == null) {
						into = new LMUnit(id, profile);
						profile.put(id, into);
					}
					for (final String field : from.keySet()) {
						if (!into.hasField(field) && !into.isBlankField(field)) {
							into.setField(field, from.getFieldAsList(field));
						}
					}
				}
			}
		}
	}

	private static Object[] concat(final Object[] a, final Object... b) {
		final Object[] result = Arrays.copyOf(a, a.length + b.length);
		System.arraycopy(b, 0, result, a.length, b.length);
		return result;
	}

	private void applyQualities(final DataTable table) {
		table.applyQualitySuffixes(CLASSIC_QUALITIES, CLASSIC_FALLBACK_QUALITIES);
		if (this.graphics != GraphicsSet.CLASSIC) {
			table.applyQualityOverrides(this.graphics.getQualities(), GRAPHICS_FIELDS);
		}
	}

	/** Whether two cells hold the same value; "1" and "1.0" are the same number. */
	private static boolean sameValue(final String a, final String b) {
		if (a.trim().equalsIgnoreCase(b.trim())) {
			return true;
		}
		try {
			return Double.parseDouble(a.trim()) == Double.parseDouble(b.trim());
		}
		catch (final NumberFormatException e) {
			return false;
		}
	}

	public WarcraftData getStandardUnits() {

		final DataTable profile = new DataTable(this.worldEditStrings);
		final DataTable unitAbilities = new DataTable(this.worldEditStrings);
		final DataTable unitBalance = new DataTable(this.worldEditStrings);
		final DataTable unitData = new DataTable(this.worldEditStrings);
		final DataTable unitUI = new DataTable(this.worldEditStrings);
		final DataTable unitWeapons = new DataTable(this.worldEditStrings);

		try {
			for (final String path : UNIT_TEXT_FILES) {
				profile.readTXT(this.source.getResourceAsStream(path), true);
			}

			readTable(unitAbilities, "Units\\UnitAbilities.slk");

			readTable(unitBalance, "Units\\UnitBalance.slk");

			readTable(unitData, "Units\\UnitData.slk");

			readTable(unitUI, "Units\\UnitUI.slk");

			readTable(unitWeapons, "Units\\UnitWeapons.slk");
			final InputStream unitSkin = this.source.getResourceAsStream("Units\\UnitSkin.txt");
			if (unitSkin != null) {
				profile.readTXT(unitSkin, true);
			}
			final InputStream unitWeaponsFunc = this.source.getResourceAsStream("Units\\UnitWeaponsFunc.txt");
			if (unitWeaponsFunc != null) {
				profile.readTXT(unitWeaponsFunc, true);
			}
			final InputStream unitWeaponsSkin = this.source.getResourceAsStream("Units\\UnitWeaponsSkin.txt");
			if (unitWeaponsSkin != null) {
				profile.readTXT(unitWeaponsSkin, true);
			}
			profile.joinTwins(unitData);
			fillFromMapTextFiles(profile, unitData.keySet(), UNIT_TEXT_FILES);
			applyQualities(profile);
			keepMapCells(profile, new String[] { "Units\\UnitSkin.txt", "Units\\UnitWeaponsSkin.txt" },
					concat(textFiles(UNIT_TEXT_FILES), "Units\\UnitWeaponsFunc.txt", null, "Units\\UnitUI.slk", unitUI,
							"Units\\UnitData.slk", unitData, "Units\\UnitBalance.slk", unitBalance,
							"Units\\UnitAbilities.slk", unitAbilities, "Units\\UnitWeapons.slk", unitWeapons));
		}
		catch (final IOException e) {
			throw new RuntimeException(e);
		}

		final WarcraftData units = new WarcraftData(this.worldEditStrings);

		units.add(profile, "Profile", false);
		units.add(unitAbilities, "UnitAbilities", true);
		units.add(unitBalance, "UnitBalance", true);
		units.add(unitData, "UnitData", true);
		units.add(unitUI, "UnitUI", true);
		units.add(unitWeapons, "UnitWeapons", true);

		return units;
	}

	public WarcraftData getStandardItems() {
		final DataTable profile = new DataTable(this.worldEditStrings);
		final DataTable itemData = new DataTable(this.worldEditStrings);

		try {
			profile.readTXT(this.source.getResourceAsStream("Units\\ItemFunc.txt"), true);
			profile.readTXT(this.source.getResourceAsStream("Units\\ItemStrings.txt"), true);
			readTable(itemData, "Units\\ItemData.slk");
			final InputStream itemSkin = this.source.getResourceAsStream("Units\\ItemSkin.txt");
			if (itemSkin != null) {
				profile.readTXT(itemSkin, true);
			}
			profile.joinTwins(itemData);
			fillFromMapTextFiles(profile, itemData.keySet(), ITEM_TEXT_FILES);
			applyQualities(profile);
			keepMapCells(profile, new String[] { "Units\\ItemSkin.txt" }, "Units\\ItemFunc.txt", null,
					"Units\\ItemStrings.txt", null, "Units\\ItemData.slk", itemData);
		}
		catch (final IOException e) {
			throw new RuntimeException(e);
		}

		final WarcraftData units = new WarcraftData(this.worldEditStrings);

		units.add(profile, "Profile", false);
		units.add(itemData, "ItemData", true);

		return units;
	}

	public WarcraftData getStandardDestructables() {
		final DataTable destructableData = new DataTable(this.worldEditStrings);

		try {
			readTable(destructableData, "Units\\DestructableData.slk");
			final InputStream unitSkin = this.source.getResourceAsStream("Units\\DestructableSkin.txt");
			if (unitSkin != null) {
				destructableData.readTXT(unitSkin, true);
			}
			applyQualities(destructableData);
			keepMapCells(destructableData, new String[] { "Units\\DestructableSkin.txt" },
					"Units\\DestructableData.slk", null);
		}
		catch (final IOException e) {
			throw new RuntimeException(e);
		}

		final WarcraftData units = new WarcraftData(this.worldEditStrings);

		units.add(destructableData, "DestructableData", true);

		return units;
	}

	public WarcraftData getStandardDoodads() {

		final DataTable destructableData = new DataTable(this.worldEditStrings);

		try {
			readTable(destructableData, "Doodads\\Doodads.slk");
			final InputStream unitSkin = this.source.getResourceAsStream("Doodads\\DoodadSkins.txt");
			if (unitSkin != null) {
				destructableData.readTXT(unitSkin, true);
			}
			applyQualities(destructableData);
			keepMapCells(destructableData, new String[] { "Doodads\\DoodadSkins.txt" }, "Doodads\\Doodads.slk", null);
		}
		catch (final IOException e) {
			throw new RuntimeException(e);
		}

		final WarcraftData units = new WarcraftData(this.worldEditStrings);

		units.add(destructableData, "DoodadData", true);

		return units;
	}

	public DataTable getStandardUnitMeta() {
		final DataTable unitMetaData = new DataTable(this.worldEditStrings);
		try {
			readTable(unitMetaData, "Units\\UnitMetaData.slk");
		}
		catch (final IOException e) {
			throw new RuntimeException(e);
		}
		return unitMetaData;
	}

	public DataTable getStandardDestructableMeta() {
		final DataTable unitMetaData = new DataTable(this.worldEditStrings);
		try {
			readTable(unitMetaData, "Units\\DestructableMetaData.slk");
		}
		catch (final IOException e) {
			throw new RuntimeException(e);
		}
		return unitMetaData;
	}

	public DataTable getStandardDoodadMeta() {
		final DataTable unitMetaData = new DataTable(this.worldEditStrings);
		try {
			readTable(unitMetaData, "Doodads\\DoodadMetaData.slk");
		}
		catch (final IOException e) {
			throw new RuntimeException(e);
		}
		return unitMetaData;
	}

	/**
	 * The texts of abilities and of buffs are in the same files, which are read once for the two tables: the second to
	 * ask is given the copy made for it.
	 */
	private DataTable readAbilityTexts() throws IOException {
		final DataTable read = this.abilityTexts;
		if (read != null) {
			this.abilityTexts = null;
			return read;
		}
		final DataTable texts = new DataTable(this.worldEditStrings);
		for (final String path : ABILITY_TEXT_FILES) {
			texts.readTXT(this.source.getResourceAsStream(path), true);
		}
		// Reforged keeps the art of buffs and effects (building fires) with that of abilities, in AbilitySkin.txt; its
		// function files have the sections without the fields.
		final InputStream abilitySkin = this.source.getResourceAsStream("Units\\AbilitySkin.txt");
		if (abilitySkin != null) {
			texts.readTXT(abilitySkin, true);
		}
		this.abilityTexts = texts.copy();
		return texts;
	}

	public WarcraftData getStandardAbilities() {

		final DataTable abilityData = new DataTable(this.worldEditStrings);
		final DataTable profile;

		try {
			profile = readAbilityTexts();
			readTable(abilityData, "Units\\AbilityData.slk");
			profile.joinTwins(abilityData);
			fillFromMapTextFiles(profile, abilityData.keySet(), ABILITY_TEXT_FILES);
			applyQualities(profile);
			keepMapCells(profile, new String[] { "Units\\AbilitySkin.txt" },
					concat(textFiles(ABILITY_TEXT_FILES), "Units\\AbilityData.slk", abilityData));
		}
		catch (final IOException e) {
			throw new RuntimeException(e);
		}

		final WarcraftData abilities = new WarcraftData(this.worldEditStrings);

		abilities.add(profile, "Profile", true);
		abilities.add(abilityData, "AbilityData", true);

		return abilities;
	}

	public WarcraftData getStandardAbilityBuffs() {
		final DataTable abilityData = new DataTable(this.worldEditStrings);
		final DataTable profile;

		try {
			profile = readAbilityTexts();
			final InputStream buffSkin = this.source.getResourceAsStream("Units\\AbilityBuffSkin.txt");
			if (buffSkin != null) {
				profile.readTXT(buffSkin, true);
			}

			readTable(abilityData, "Units\\AbilityBuffData.slk");
			profile.joinTwins(abilityData);
			fillFromMapTextFiles(profile, abilityData.keySet(), ABILITY_TEXT_FILES);
			applyQualities(profile);
			keepMapCells(profile, new String[] { "Units\\AbilitySkin.txt", "Units\\AbilityBuffSkin.txt" },
					concat(textFiles(ABILITY_TEXT_FILES), "Units\\AbilityBuffData.slk", abilityData));
		}
		catch (final IOException e) {
			throw new RuntimeException(e);
		}

		final WarcraftData abilities = new WarcraftData(this.worldEditStrings);

		abilities.add(profile, "Profile", false);
		abilities.add(abilityData, "AbilityData", true);

		return abilities;
	}

	public WarcraftData getStandardUpgrades() {
		final DataTable profile = new DataTable(this.worldEditStrings);
		final DataTable upgradeData = new DataTable(this.worldEditStrings);

		try {
			profile.readTXT(this.source.getResourceAsStream("Units\\CampaignUpgradeFunc.txt"), true);
			profile.readTXT(this.source.getResourceAsStream("Units\\CampaignUpgradeStrings.txt"), true);
			profile.readTXT(this.source.getResourceAsStream("Units\\HumanUpgradeFunc.txt"), true);
			profile.readTXT(this.source.getResourceAsStream("Units\\HumanUpgradeStrings.txt"), true);
			profile.readTXT(this.source.getResourceAsStream("Units\\NeutralUpgradeFunc.txt"), true);
			profile.readTXT(this.source.getResourceAsStream("Units\\NeutralUpgradeStrings.txt"), true);
			profile.readTXT(this.source.getResourceAsStream("Units\\NightElfUpgradeFunc.txt"), true);
			profile.readTXT(this.source.getResourceAsStream("Units\\NightElfUpgradeStrings.txt"), true);
			profile.readTXT(this.source.getResourceAsStream("Units\\OrcUpgradeFunc.txt"), true);
			profile.readTXT(this.source.getResourceAsStream("Units\\OrcUpgradeStrings.txt"), true);
			profile.readTXT(this.source.getResourceAsStream("Units\\UndeadUpgradeFunc.txt"), true);
			profile.readTXT(this.source.getResourceAsStream("Units\\UndeadUpgradeStrings.txt"), true);

			final InputStream upgradeSkin = this.source.getResourceAsStream("Units\\UpgradeSkin.txt");
			if (upgradeSkin != null) {
				profile.readTXT(upgradeSkin, true);
			}

			readTable(upgradeData, "Units\\UpgradeData.slk");
			profile.joinTwins(upgradeData);
			fillFromMapTextFiles(profile, upgradeData.keySet(), UPGRADE_TEXT_FILES);
			applyQualities(profile);
			keepMapCells(profile, new String[] { "Units\\UpgradeSkin.txt" },
					concat(textFiles(UPGRADE_TEXT_FILES), "Units\\UpgradeData.slk", upgradeData));
		}
		catch (final IOException e) {
			throw new RuntimeException(e);
		}

		final WarcraftData units = new WarcraftData(this.worldEditStrings);

		units.add(profile, "Profile", false);
		units.add(upgradeData, "UpgradeData", true);

		return units;
	}

	public DataTable getStandardUpgradeMeta() {
		final DataTable unitMetaData = new DataTable(this.worldEditStrings);
		try {
			readTable(unitMetaData, "Units\\UpgradeMetaData.slk");
		}
		catch (final IOException e) {
			throw new RuntimeException(e);
		}
		return unitMetaData;
	}

	public DataTable getStandardUpgradeEffectMeta() {
		final DataTable unitMetaData = new DataTable(this.worldEditStrings);
		try {
			readTable(unitMetaData, "Units\\UpgradeEffectMetaData.slk");
		}
		catch (final IOException e) {
			throw new RuntimeException(e);
		}
		return unitMetaData;
	}

	public DataTable getStandardAbilityMeta() {
		final DataTable unitMetaData = new DataTable(this.worldEditStrings);
		try {
			readTable(unitMetaData, "Units\\AbilityMetaData.slk");
		}
		catch (final IOException e) {
			throw new RuntimeException(e);
		}
		return unitMetaData;
	}

	public DataTable getStandardAbilityBuffMeta() {
		final DataTable unitMetaData = new DataTable(this.worldEditStrings);
		try {
			readTable(unitMetaData, "Units\\AbilityBuffMetaData.slk");
		}
		catch (final IOException e) {
			throw new RuntimeException(e);
		}
		return unitMetaData;
	}

	public DataTable getWorldEditData() {
		final DataTable unitMetaData = new DataTable(this.worldEditStrings);
		try {
			unitMetaData.readTXT(this.source.getResourceAsStream("UI\\WorldEditData.txt"), true);
		}
		catch (final IOException e) {
			throw new RuntimeException(e);
		}
		return unitMetaData;
	}

	public WorldEditStrings getWorldEditStrings() {
		return this.worldEditStrings;
	}

	public static class WarcraftData implements ObjectData {
		WorldEditStrings worldEditStrings;
		List<DataTable> tables = new ArrayList<>();
		Map<StringKey, DataTable> tableMap = new HashMap<>();
		Map<StringKey, WarcraftObject> units = new HashMap<>();
		/** The objects whose id differs only in case from one in the map above. */
		private final Map<String, WarcraftObject> twins = new HashMap<>();

		public WarcraftData(final WorldEditStrings worldEditStrings) {
			this.worldEditStrings = worldEditStrings;
		}

		@Override
		public String getLocalizedString(final String key) {
			return this.worldEditStrings.getString(key);
		}

		public void add(final DataTable data, final String name, final boolean canMake) {
			this.tableMap.put(new StringKey(name), data);
			this.tables.add(data);
			if (canMake) {
				for (final String id : data.keySet()) {
					final WarcraftObject known = object(id);
					// Tables may write the id of one object in different cases; two rows of one table are two objects.
					if ((known == null) || (!known.id.equals(id) && (data.getExact(known.id) != null))) {
						put(new WarcraftObject(data.get(id).getId(), this));
					}
				}
			}
		}

		private WarcraftObject object(final String id) {
			final WarcraftObject object = this.units.get(new StringKey(id));
			if ((object != null) && object.hasTwin && !object.id.equals(id)) {
				final WarcraftObject twin = this.twins.get(id);
				return twin == null ? object : twin;
			}
			return object;
		}

		private void put(final WarcraftObject object) {
			final WarcraftObject known = this.units.putIfAbsent(object.key, object);
			if (known == null) {
				return;
			}
			if (known.id.equals(object.id)) {
				object.hasTwin = known.hasTwin;
				this.units.put(object.key, object);
			}
			else {
				known.hasTwin = true;
				object.hasTwin = true;
				this.twins.put(object.id, object);
			}
		}

		public List<DataTable> getTables() {
			return this.tables;
		}

		/**
		 * Packs the fields of all objects for reading. The tables of the game's data are some twenty megabytes of
		 * hash slots a quarter to two thirds empty; a field set later makes its object's table a hash table again.
		 */
		public void compactFields() {
			final Map<FieldMap.SameElements, FieldMap.SameElements> known = new HashMap<>();
			for (final DataTable table : this.tables) {
				table.compactFields(known);
			}
		}

		/**
		 * Lets go of the table rows that are of no object here, once the data is final: the text files of abilities
		 * and of buffs are the same ones, so each table also held every row of the other. An object reads only the
		 * rows of its own id.
		 */
		public void dropRowsWithoutObject() {
			for (final DataTable table : this.tables) {
				table.retainRows(this.units.keySet());
			}
		}

		public void setTables(final List<DataTable> tables) {
			this.tables = tables;
		}

		public DataTable getTable(final String tableName) {
			return this.tableMap.get(new StringKey(tableName));
		}

		@Override
		public GameObject get(final String id) {
			return object(id);
		}

		@Override
		public void setValue(final String slk, final String id, final String field, final String value) {
			get(id).setField(slk, field, value);
		}

		@Override
		public Set<String> keySet() {
			final Set<String> keySet = new HashSet<>();
			for (final StringKey key : this.units.keySet()) {
				keySet.add(key.getString());
			}
			keySet.addAll(this.twins.keySet());
			return keySet;
		}

		@Override
		public void cloneUnit(final String parentId, final String cloneId) {
			final WarcraftObject parent = object(parentId);
			final WarcraftObject clone = new WarcraftObject(cloneId, this);
			for (final DataTable table : this.tables) {
				table.cloneRow(parent == null ? table.get(parentId) : parent.row(table), clone.key);
			}
			put(clone);
			// Measured: a custom unit's script name (UnitId2String) is not its parent's but custom_ and its own id.
			final DataTable unitUi = this.tableMap.get(new StringKey("UnitUI"));
			final Element unitUiClone = unitUi == null ? null : clone.row(unitUi);
			if (unitUiClone != null) {
				unitUiClone.setField("name", "custom_" + cloneId);
			}
		}

		@Override
		public void inheritFrom(String childKey, String parentKey) {
			inherit(this.tables, childKey, parentKey);
		}

		/** Only the texts of the object, those of the Profile table. */
		public void inheritTextsFrom(final String childKey, final String parentKey) {
			inherit(Collections.singletonList(getTable("Profile")), childKey, parentKey);
		}

		private void inherit(final List<DataTable> from, final String childKey, final String parentKey) {
			if (this.twins.isEmpty()) {
				// every object has the row of its id then, whatever the case
				final StringKey child = new StringKey(childKey);
				final StringKey parent = new StringKey(parentKey);
				for (final DataTable table : from) {
					table.inheritRow(table.get(child), childKey, table.get(parent));
				}
				return;
			}
			final WarcraftObject child = object(childKey);
			final WarcraftObject parent = object(parentKey);
			for (final DataTable table : from) {
				table.inheritRow(child == null ? table.get(childKey) : child.row(table), childKey,
						parent == null ? table.get(parentKey) : parent.row(table));
			}
		}
	}

	/** Reads an object without what a graphics package changed in it. */
	private static final class ClassicObject extends WarcraftObject {
		private final WarcraftObject object;

		private ClassicObject(final WarcraftObject object) {
			super(object.id, object.dataSource);
			this.object = object;
		}

		@Override
		Element row(final DataTable table) {
			return this.object.row(table);
		}

		@Override
		FieldList fieldList(final String field) {
			for (final DataTable table : this.dataSource.getTables()) {
				final Element element = row(table);
				final FieldList list = element == null ? null : element.classicList(field);
				if (list != null) {
					return list;
				}
			}
			return null;
		}

		@Override
		public GameObject getClassic() {
			return this;
		}
	}

	public static class WarcraftObject implements GameObject {
		String id;
		private final StringKey key;
		WarcraftData dataSource;
		/** Another object has the id in another case. */
		private boolean hasTwin;

		public WarcraftObject(final String id, final WarcraftData dataSource) {
			this.id = id;
			this.key = new StringKey(id);
			// kept in the key, which every read of the object needs once for each table
			this.key.hashCode();
			this.dataSource = dataSource;
		}

		Element row(final DataTable table) {
			final Element row = this.hasTwin ? table.get(this.id) : table.get(this.key);
			if (this.hasTwin && (row != null) && !row.getId().equals(this.id)
					&& this.dataSource.object(row.getId()).id.equals(row.getId())) {
				return null;
			}
			return row;
		}

		public void setField(final String field, final String value, final int index) {
			if (index == -1) {
				setField(field, value);
				return;
			}
			for (final DataTable table : this.dataSource.getTables()) {
				final Element element = row(table);
				if ((element != null) && element.hasField(field)) {
					element.setField(field, value, index);
					return;
				}
			}
		}

		@Override
		public void setField(final String slk, final String field, final String value, final int index) {
			if (index == -1) {
				setField(slk, field, value);
				return;
			}
			DataTable slkTable = this.dataSource.getTable(slk);
			if (slkTable == null) {
				this.dataSource.add(new DataTable(StringBundle.EMPTY), slk, false);
				slkTable = this.dataSource.getTable(slk);
			}
			Element element = row(slkTable);
			if (element == null) {
				element = new LMUnit(this.id, slkTable);
				slkTable.put(this.id, element);
			}
			element.setField(field, value, index);
			for (final Element shadowing : shadowing(slkTable, field)) {
				shadowing.setField(field, value, index);
			}
		}

		@Override
		public void clearFieldList(final String slk, final String field) {
			DataTable slkTable = this.dataSource.getTable(slk);
			if (slkTable == null) {
				this.dataSource.add(new DataTable(StringBundle.EMPTY), slk, false);
				slkTable = this.dataSource.getTable(slk);
			}
			Element element = row(slkTable);
			if (element == null) {
				element = new LMUnit(this.id, slkTable);
				slkTable.put(this.id, element);
			}
			element.clearFieldList(slk, field);
			for (final Element shadowing : shadowing(slkTable, field)) {
				shadowing.clearFieldList(slk, field);
			}
		}

		/** The rows are looked up once: a map's abilities have up to a few million levels of fields. */
		@Override
		public void carryLastLevel(final String slk, final LevelFieldNames fields, final int levels,
				final int highest) {
			final List<Element> rows = new ArrayList<>(2);
			for (final DataTable table : this.dataSource.getTables()) {
				final Element row = row(table);
				if (row != null) {
					rows.add(row);
				}
			}
			int last = Math.min(levels, highest) + 1;
			FieldList values = null;
			while ((values == null) && (last > 1)) {
				last--;
				final int hash = fields.hash(last);
				for (final Element row : rows) {
					final FieldList found = row.fields.hasHash(hash) ? row.fields.get(fields.get(last), hash) : null;
					if (found != null) {
						values = HashedGameObject.text(found).isEmpty() ? null : found;
						break;
					}
				}
			}
			if ((values == null) || (last == levels)) {
				return;
			}
			DataTable slkTable = this.dataSource.getTable(slk);
			if (slkTable == null) {
				this.dataSource.add(new DataTable(StringBundle.EMPTY), slk, false);
				slkTable = this.dataSource.getTable(slk);
			}
			Element target = row(slkTable);
			if (target == null) {
				target = new LMUnit(this.id, slkTable);
				slkTable.put(this.id, target);
			}
			rows.clear();
			for (final DataTable table : this.dataSource.getTables()) {
				if (table == slkTable) {
					break;
				}
				final Element row = row(table);
				if (row != null) {
					rows.add(row);
				}
			}
			for (int level = last + 1; level <= levels; level++) {
				final String field = fields.get(level);
				target.setField(field, values);
				// those that hide the field, as in setField
				for (final Element row : rows) {
					if (row.hasField(field)) {
						row.setField(field, values);
					}
				}
			}
		}

		@Override
		public int getHighestNamedLevel() {
			int highest = 0;
			for (final DataTable table : this.dataSource.getTables()) {
				final Element row = row(table);
				if (row != null) {
					highest = Math.max(highest, row.fields.highestNumberedName());
				}
			}
			return highest;
		}

		@Override
		public void setFieldRange(final String slk, final String field, final String value, final int from,
				final int to) {
			if (from >= to) {
				return;
			}
			// the first one makes the table and the row where they are missing
			setField(slk, field, value, from);
			final DataTable slkTable = this.dataSource.getTable(slk);
			row(slkTable).setFieldRange(field, value, from, to);
			for (final Element shadowing : shadowing(slkTable, field)) {
				shadowing.setFieldRange(field, value, from, to);
			}
		}

		/**
		 * The entries of this object in the tables read before the given one that have the field too, which a read
		 * of the field finds first: the 2.0 and later skin files (in the Profile table) repeat fields of the unit
		 * tables, and a change of the map's object data or of its own table must not be hidden by them.
		 */
		private List<Element> shadowing(final DataTable slkTable, final String field) {
			List<Element> found = Collections.emptyList();
			for (final DataTable table : this.dataSource.getTables()) {
				if (table == slkTable) {
					break;
				}
				final Element element = row(table);
				if ((element != null) && element.hasField(field)) {
					if (found.isEmpty()) {
						found = new ArrayList<>(1);
					}
					found.add(element);
				}
			}
			return found;
		}

		/** The values of the field in the first table that has it, null without one. */
		FieldList fieldList(final String field) {
			final int hash = StringKey.hashOf(field);
			for (final DataTable table : this.dataSource.getTables()) {
				final Element element = row(table);
				if (element != null) {
					final FieldList list = element.fields.get(field, hash);
					if (list != null) {
						return list;
					}
				}
			}
			return null;
		}

		@Override
		public GameObject getClassic() {
			for (final DataTable table : this.dataSource.getTables()) {
				final Element element = row(table);
				if ((element != null) && element.hasClassicValues()) {
					return new ClassicObject(this);
				}
			}
			return this;
		}

		@Override
		public String getField(final String field, final int index) {
			final FieldList list = fieldList(field);
			return list == null ? "" : HashedGameObject.textAt(list, index);
		}

		@Override
		public List<String> getFieldAsList(final String field) {
			final FieldList list = fieldList(field);
			return list == null ? Collections.emptyList() : list;
		}

		@Override
		public int getFieldValue(final String field, final int index) {
			final FieldList list = fieldList(field);
			return list == null ? 0 : HashedGameObject.intAt(list, index, 0);
		}

		@Override
		public void setField(final String field, final String value) {
			for (final DataTable table : this.dataSource.getTables()) {
				final Element element = row(table);
				if ((element != null) && element.hasField(field)) {
					element.setField(field, value);
					return;
				}
			}
			final Element element = row(this.dataSource.tables.get(0));
			element.setField(field, value);
		}

		@Override
		public void setField(final String slk, final String field, final String value) {
			DataTable slkTable = this.dataSource.getTable(slk);
			if (slkTable == null) {
				this.dataSource.add(new DataTable(StringBundle.EMPTY), slk, false);
				slkTable = this.dataSource.getTable(slk);
			}
			Element element = row(slkTable);
			if (element == null) {
				element = new LMUnit(this.id, slkTable);
				slkTable.put(this.id, element);
			}
			element.setField(field, value);
			for (final Element shadowing : shadowing(slkTable, field)) {
				shadowing.setField(field, value);
			}
		}

		@Override
		public String getField(final String field) {
			final FieldList list = fieldList(field);
			return list == null ? "" : HashedGameObject.text(list);
		}

		@Override
		public int getFieldValue(final String field) {
			final FieldList list = fieldList(field);
			return list == null ? 0 : SafeParse.parseInt(HashedGameObject.text(list));
		}

		@Override
		public float getFieldFloatValue(final String field) {
			final FieldList list = fieldList(field);
			return list == null ? 0f : SafeParse.parseFloat(HashedGameObject.text(list));
		}

		@Override
		public float getFieldFloatValue(final String field, final int index) {
			final FieldList list = fieldList(field);
			return list == null ? 0f : HashedGameObject.floatAt(list, index, 0f);
		}

		/*
		 * (non-Javadoc) I'm not entirely sure this is still safe to use
		 *
		 * @see com.hiveworkshop.wc3.units.GameObject#getFieldAsList(java.lang. String)
		 */
		@Override
		public List<? extends GameObject> getFieldAsList(final String field, final ObjectData objectData) {
			for (final DataTable table : this.dataSource.getTables()) {
				final Element element = row(table);
				if ((element != null) && element.hasField(field)) {
					return element.getFieldAsList(field, objectData);
				}
			}
			return new ArrayList<>();// empty list if not found
		}

		@Override
		public String getId() {
			return this.id;
		}

		@Override
		public ObjectData getTable() {
			return this.dataSource;
		}

		/** Not the column of the same name in UnitUI.slk: that is the legacy name. */
		@Override
		public String getTextFileName() {
			final DataTable profile = this.dataSource.getTable("Profile");
			final Element element = profile == null ? null : row(profile);
			return (element != null) && element.hasField("Name") ? element.getField("Name", 0) : null;
		}

		@Override
		public String getLegacyName() {
			final DataTable dataTable = this.dataSource.tableMap.get(new StringKey("UnitUI"));
			if (dataTable != null) {
				final Element element = row(dataTable);
				if (element != null) {
					return element.getField("name");
				}
				else {
					return null;
				}
			}
			return null;
		}

		/** The object an object without a name of its own is named by, or null. */
		private WarcraftObject namedBy() {
			if (getField("Name").length() >= 1) {
				return null;
			}
			final String code = getField("code");
			return code.equals(this.id) || (code.length() < 4) ? null
					: (WarcraftObject) this.dataSource.get(code.substring(0, 4));
		}

		/** Whether the objects this one is named by lead back to it. */
		private boolean isNamedByItself() {
			// the second walker, at half the speed, meets the first in a circle that this object only leads into
			WarcraftObject slow = this;
			boolean step = false;
			for (WarcraftObject at = namedBy(); at != null; at = at.namedBy()) {
				if (at == this) {
					return true;
				}
				if (at == slow) {
					return false;
				}
				if (step) {
					slow = slow.namedBy();
				}
				step = !step;
			}
			return false;
		}

		@Override
		public String getName() {
			String name = getField("Name");
			boolean nameKnown = name.length() >= 1;
			final WarcraftObject other = namedBy();
			if ((other != null) && !isNamedByItself()) {
				name = other.getName();
				nameKnown = true;
			}
			if (!nameKnown && (getField("EditorName").length() > 1)) {
				name = getField("EditorName");
				nameKnown = true;
			}
			if (!nameKnown && (getField("Editorname").length() > 1)) {
				name = getField("Editorname");
				nameKnown = true;
			}
			if (!nameKnown && (getField("BuffTip").length() > 1)) {
				name = getField("BuffTip");
				nameKnown = true;
			}
			if (!nameKnown && (getField("Bufftip").length() > 1)) {
				name = getField("Bufftip");
				nameKnown = true;
			}
			if (nameKnown && name.startsWith("WESTRING")) {
				if (!name.contains(" ")) {
					name = this.dataSource.getLocalizedString(name);
				}
				else {
					final String[] names = name.split(" ");
					name = "";
					for (final String subName : names) {
						if (name.length() > 0) {
							name += " ";
						}
						if (subName.startsWith("WESTRING")) {
							name += this.dataSource.getLocalizedString(subName);
						}
						else {
							name += subName;
						}
					}
				}
				if (name.startsWith("\"") && name.endsWith("\"")) {
					name = name.substring(1, name.length() - 1);
				}
				setField("Name", name);
			}
			if (!nameKnown) {
				name = this.dataSource.getLocalizedString("WESTRING_UNKNOWN") + " '" + getId() + "'";
			}
			if (getField("campaign").startsWith("1") && Character.isUpperCase(getId().charAt(0))) {
				name = getField("Propernames");
				if (name.contains(",")) {
					name = name.split(",")[0];
				}
			}
			String suf = getField("EditorSuffix");
			if ((suf.length() > 0) && !suf.equals("_")) {
				if (suf.startsWith("WESTRING")) {
					suf = this.dataSource.getLocalizedString(suf);
				}
				if (!suf.startsWith(" ")) {
					name += " ";
				}
				name += suf;
			}
			return name;
		}

		@Override
		public Set<String> keySet() {
			final Set<String> keySet = new HashSet<>();
			for (final DataTable table : this.dataSource.tables) {
				final Element element = row(table);
				if (element != null) {
					keySet.addAll(element.keySet());
				}
			}
			return keySet;
		}
	}

	private StandardObjectData() {
		this.graphics = GraphicsSet.CLASSIC;
		this.mapFiles = null;
	}
}
