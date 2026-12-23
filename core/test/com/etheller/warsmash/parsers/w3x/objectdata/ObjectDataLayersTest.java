package com.etheller.warsmash.parsers.w3x.objectdata;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.units.ObjectData;
import com.etheller.warsmash.util.DataErrors;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CAbilityData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CDestructableData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CItemData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CPathingTextures;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUnitData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUpgradeData;

/** The object data files of a map and of its campaign laid over the tables, for each of the seven kinds. */
class ObjectDataLayersTest {
	/** A kind of object with two number fields and a text field, and a field with levels where the kind has them. */
	enum Kind {
		UNIT("w3u", 'h', "udef,def", "ulum,lumbercost", "umdl,file", null) {
			@Override
			ObjectData of(final Warcraft3MapRuntimeObjectData data) {
				return data.getUnits();
			}
		},
		ITEM("w3t", 'r', "igol,goldcost", "ihtp,HP", "icla,class", null) {
			@Override
			ObjectData of(final Warcraft3MapRuntimeObjectData data) {
				return data.getItems();
			}
		},
		DOODAD("w3d", 'Y', "dhps,HP", "dvar,numVar", "dfil,file", "dvr1,vertR0") {
			@Override
			ObjectData of(final Warcraft3MapRuntimeObjectData data) {
				return data.getDoodads();
			}
		},
		DESTRUCTABLE("w3b", 'L', "bhps,HP", "bvar,numVar", "bfil,file", null) {
			@Override
			ObjectData of(final Warcraft3MapRuntimeObjectData data) {
				return data.getDestructibles();
			}
		},
		ABILITY("w3a", 'A', "aher,hero", "alev,levels", "aart,Art", "amcs,Cost") {
			@Override
			ObjectData of(final Warcraft3MapRuntimeObjectData data) {
				return data.getAbilities();
			}
		},
		BUFF("w3h", 'B', "feff,isEffect", "ftip,Bufftip", "ftat,Targetart", null) {
			@Override
			ObjectData of(final Warcraft3MapRuntimeObjectData data) {
				return data.getBuffs();
			}
		},
		UPGRADE("w3q", 'R', "gglb,goldbase", "gba1,base1", "gar1,Art", "greq,Requires") {
			@Override
			ObjectData of(final Warcraft3MapRuntimeObjectData data) {
				return data.getUpgrades();
			}
		};

		private final String extension;
		private final String base;
		private final String otherBase;
		private final String first;
		private final String second;
		private final String text;
		private final String levels;

		Kind(final String extension, final char base, final String first, final String second, final String text,
				final String levels) {
			this.extension = extension;
			this.base = base + "004";
			this.otherBase = base + "008";
			this.first = first;
			this.second = second;
			this.text = text;
			this.levels = levels;
		}

		abstract ObjectData of(Warcraft3MapRuntimeObjectData data);

		private boolean hasLevels() {
			return this.levels != null;
		}

		private BigObjectMap.Table table() {
			return new BigObjectMap.Table((this == DOODAD) || (this == ABILITY) || (this == UPGRADE));
		}
	}

	private static String id(final String field) {
		return field.substring(0, 4);
	}

	private static String name(final String field) {
		return field.substring(5);
	}

	@TempDir
	Path folder;

	@BeforeEach
	void tables() throws IOException {
		final BigObjectMap map = new BigObjectMap();
		map.baseObjects = 12;
		map.units = map.items = map.abilities = map.upgrades = map.buffs = map.destructables = map.doodads = 0;
		map.write(this.folder);
		DataErrors.clear();
	}

	@AfterEach
	void clear() {
		DataErrors.clear();
	}

	private Warcraft3MapRuntimeObjectData load() throws IOException {
		return Warcraft3MapRuntimeObjectData.load(new FolderDataSource(this.folder), true);
	}

	private void write(final Kind kind, final String file, final BigObjectMap.Table table) throws IOException {
		table.write(this.folder.resolve(file + "." + kind.extension));
	}

	/** The name of a level of the field with levels: the second level of an upgrade's field is its first number. */
	private static String level(final Kind kind, final int level) {
		return name(kind.levels) + (kind == Kind.UPGRADE ? (level == 1 ? "" : "" + (level - 1)) : "" + level);
	}

	/** The first number and the first level are of this file, the others are added when it has them. */
	private static void changes(final Kind kind, final BigObjectMap.Table table, final int value,
			final boolean second, final boolean text) {
		table.integer(id(kind.first), 0, 1, value);
		if (second) {
			table.integer(id(kind.second), 0, 1, value);
		}
		if (text) {
			table.string(id(kind.text), 0, 0, "one" + value + ",two" + value);
		}
		if (kind.hasLevels()) {
			table.integer(id(kind.levels), 1, 0, value);
			if (second) {
				table.integer(id(kind.levels), 2, 0, value);
			}
		}
	}

	/**
	 * The map's change of a field and a level wins over its campaign's, a field or level only one of them changes has
	 * that change, and a new object is made from the base the map gives it.
	 */
	@ParameterizedTest
	@EnumSource(Kind.class)
	void theMapWinsOverItsCampaignFieldByFieldAndLevelByLevel(final Kind kind) throws IOException {
		for (final boolean custom : new boolean[] { false, true }) {
			final BigObjectMap.Table campaign = kind.table();
			campaign.object(kind.base, custom ? "x000" : null);
			changes(kind, campaign, 3, true, true);
			final BigObjectMap.Table map = kind.table();
			map.object(custom ? kind.otherBase : kind.base, custom ? "x000" : null);
			changes(kind, map, 5, false, false);
			write(kind, "war3campaign", campaign);
			write(kind, "war3map", map);
			final ObjectData data = kind.of(load());
			final GameObject object = data.get(custom ? "x000" : kind.base);
			assertEquals("5", object.getField(name(kind.first)));
			assertEquals("3", object.getField(name(kind.second), 0));
			// a text field that is no list is the whole text
			assertEquals(kind == Kind.ABILITY ? "one3,two3" : "one3", object.getField(name(kind.text), 0));
			if (kind.hasLevels()) {
				assertEquals("5", object.getField(level(kind, 1)));
				assertEquals("3", object.getField(level(kind, 2)));
			}
			if (custom) {
				// a field neither file changes, which differs from object to object in the made-up tables
				final GameObject base = data.get(kind.otherBase);
				for (final String field : base.keySet()) {
					if (field.startsWith("filler")) {
						assertEquals(base.getField(field), object.getField(field));
					}
				}
			}
		}
	}

	/** Today's order of the four files; what the art files do to other fields in the original game is not known. */
	@ParameterizedTest
	@EnumSource(Kind.class)
	void theFilesAreLaidOverEachOtherInTheirOrder(final Kind kind) throws IOException {
		final String[] files = { "war3campaignSkin", "war3campaign", "war3map", "war3mapSkin" };
		for (int i = 0; i < files.length; i++) {
			final BigObjectMap.Table table = kind.table();
			table.object(kind.base, null);
			// each file changes one field less than the one before it
			if (i < 3) {
				table.integer(id(kind.first), 0, 1, 2 + i);
			}
			if (i < 2) {
				table.integer(id(kind.second), 0, 1, 2 + i);
			}
			table.string(id(kind.text), 0, 0, files[i] + ".mdl");
			write(kind, files[i], table);
			final GameObject object = kind.of(load()).get(kind.base);
			assertEquals("" + Math.min(4, 2 + i), object.getField(name(kind.first)));
			assertEquals("" + Math.min(3, 2 + i), object.getField(name(kind.second), 0));
			assertEquals(files[i] + ".mdl", object.getField(name(kind.text), 0));
		}
	}

	/** A list the map gives is the whole list, nothing of the campaign's longer one is left. */
	@Test
	void aListOfTheMapReplacesTheCampaignsWhole() throws IOException {
		for (final String[] file : new String[][] { { "war3campaign", "u001,u002,u003" }, { "war3map", "u009" } }) {
			final BigObjectMap.Table table = Kind.UNIT.table();
			table.object("h004", null);
			table.string("utra", 0, 0, file[1]);
			table.string("uabi", 0, 0, file[1]);
			write(Kind.UNIT, file[0], table);
		}
		final GameObject unit = load().getUnits().get("h004");
		assertEquals("u009", unit.getField("Trains"));
		assertEquals("u009", unit.getField("abilList"));
	}

	private static List<String> problems(final String id) {
		final List<String> found = new ArrayList<>();
		for (final String entry : DataErrors.entries()) {
			if (entry.contains("object data") && entry.contains(id)) {
				found.add(entry);
			}
		}
		return found;
	}

	/**
	 * An object made from one that is missing or comes later in the file (or from itself) has its changes and nothing
	 * else; the objects around it are whole.
	 */
	@ParameterizedTest
	@EnumSource(Kind.class)
	void anObjectWithoutItsBaseHasItsOwnChanges(final Kind kind) throws IOException {
		final BigObjectMap.Table table = kind.table();
		for (final String[] object : new String[][] { { kind.base, "x000" }, { "zzzz", "x001" }, { "x003", "x002" },
				{ "x002", "x003" }, { "x004", "x004" }, { "x000", "x005" } }) {
			table.object(object[0], object[1]);
			table.integer(id(kind.first), 0, 1, 7);
		}
		write(kind, "war3map", table);
		final ObjectData data = assertTimeoutPreemptively(Duration.ofSeconds(30), () -> kind.of(load()));
		final int whole = data.get(kind.base).keySet().size();
		for (final String id : new String[] { "x000", "x001", "x002", "x003", "x004", "x005" }) {
			assertEquals("7", data.get(id).getField(name(kind.first)), id);
			data.get(id).getName();
		}
		assertEquals(whole, data.get("x000").keySet().size());
		assertEquals(whole, data.get("x005").keySet().size());
		assertEquals(1, data.get("x001").keySet().size());
		assertEquals(1, data.get("x002").keySet().size());
		// made from the one before it, which only had its change
		assertEquals(1, data.get("x003").keySet().size());
		assertEquals(0, problems("x000").size());
		assertEquals(1, problems("x001").size());
		assertEquals(1, problems("x002").size());
		assertEquals(0, problems("x003").size());
		assertEquals(1, problems("x004").size());
	}

	/** A change whose data pointer names another field does not take the place of the one that names its own. */
	@Test
	void aChangeForAnotherDataFieldLeavesTheRightOne() throws IOException {
		final BigObjectMap.Table table = Kind.ABILITY.table();
		table.object("A004", null);
		table.integer("dat2", 1, 2, 60);
		table.integer("dat2", 1, 7, 61);
		table.integer("dat1", 1, 1, 62);
		table.integer("dat1", 1, 1, 63);
		write(Kind.ABILITY, "war3map", table);
		final GameObject ability = load().getAbilities().get("A004");
		assertEquals("60", ability.getField("DataB1"));
		assertEquals("63", ability.getField("DataA1"));
	}

	/** The game makes the types of such objects too, some of them all when it starts. */
	@Test
	void typesAreMadeOfObjectsWithoutABase() throws IOException {
		for (final Kind kind : Kind.values()) {
			final BigObjectMap.Table table = kind.table();
			table.object("zzzz", "x001");
			table.integer(id(kind.first), 0, 1, 1);
			write(kind, "war3map", table);
		}
		final War3ID id = War3ID.fromString("x001");
		final Warcraft3MapRuntimeObjectData data = load();
		final CPathingTextures textures = new CPathingTextures(new FolderDataSource(this.folder));
		assertEquals(0, new CItemData(data.getItems(), 1).getItemType(id).getMaxLife());
		final CUpgradeData upgrades = new CUpgradeData(null, data.getUpgrades(), data.getStandardUpgradeEffectMeta(),
				1);
		assertEquals(0, upgrades.getType(id).getLevelCount());
		assertEquals(1, new CDestructableData(data.getDestructibles(), textures).getUnitType(id).getMaxLife());
		assertEquals(1, new CUnitData(null, data.getUnits(), null, upgrades, textures, 1, 1).getUnitType(id)
				.getDefense());
		assertEquals(null, new CAbilityData(data.getAbilities(), 1, Collections.emptyList()).getAbilityType(id));
	}

	@ParameterizedTest
	@EnumSource(Kind.class)
	void anUnknownFieldIsLeftOutAndTheObjectNamedOnce(final Kind kind) throws IOException {
		final BigObjectMap.Table table = kind.table();
		table.object(kind.base, null);
		table.integer("zzz1", 0, 0, 1);
		table.integer(id(kind.first), 0, 1, 7);
		table.string("zzz2", 0, 0, "text");
		table.object("none", null);
		table.integer(id(kind.first), 0, 1, 7);
		write(kind, "war3map", table);
		final ObjectData data = kind.of(load());
		assertEquals("7", data.get(kind.base).getField(name(kind.first)));
		assertEquals(1, problems(kind.base).size());
		assertEquals(1, problems("none").size());
		assertEquals(null, data.get("none"));
	}

	@Test
	void levelsAndDataPointersThatCannotBeAreLeftOut() throws IOException {
		final BigObjectMap.Table table = Kind.ABILITY.table();
		table.object("A004", "x000");
		table.integer("alev", 0, 0, 3);
		table.integer("amcs", 2, 0, 50);
		table.string("atp1", 2, 0, "Two");
		table.integer("dat2", 1, 2, 60);
		table.integer("amcs", -4, 0, 1);
		table.integer("amcs", Integer.MAX_VALUE, 0, 1);
		table.string("atp1", Integer.MAX_VALUE, 0, "Far");
		table.string("atp1", Integer.MIN_VALUE, 0, "Before");
		table.integer("dat1", 1, 12, 1);
		table.integer("dat3", 1, -1, 1);
		table.integer("alev", 0, 0, Integer.MAX_VALUE);
		table.object("A004", "x001");
		table.integer("amcs", 1, 0, 8);
		write(Kind.ABILITY, "war3map", table);
		final ObjectData data = assertTimeoutPreemptively(Duration.ofSeconds(30), () -> load().getAbilities());
		final GameObject ability = data.get("x000");
		final GameObject base = data.get("A004");
		assertEquals("50", ability.getField("Cost2"));
		assertEquals("Two", ability.getField("Tip", 1));
		assertEquals("60", ability.getField("DataB1"));
		assertEquals(base.getField("Cost1"), ability.getField("Cost1"));
		assertEquals(base.getField("DataA1"), ability.getField("DataA1"));
		assertEquals(base.getField("DataC1"), ability.getField("DataC1"));
		assertEquals("", ability.getField("Cost-4"));
		assertEquals("8", data.get("x001").getField("Cost1"));
		assertEquals(1, problems("x000").size());
		assertEquals(0, problems("x001").size());
	}
}
