package com.etheller.warsmash.units;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Duration;
import java.util.Arrays;
import java.util.EnumSet;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.datasources.GraphicsSet;
import com.etheller.warsmash.units.StandardObjectData.WarcraftData;
import com.etheller.warsmash.units.collapsed.CollapsedObjectData;
import com.etheller.warsmash.units.custom.Change;
import com.etheller.warsmash.units.custom.ObjectDataChangeEntry;
import com.etheller.warsmash.units.custom.War3ObjectDataChangeset;
import com.etheller.warsmash.units.manager.MutableObjectData.WorldEditorDataType;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbstractCAbilityTypeDefinition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;

/** The values of ability levels above those the ability table has columns for, and of those the map leaves out. */
class AbilityLevelFieldsTest {
	private static final String[] COLUMNS = { "alias", "code", "levels", "Cost1", "Cost2", "Cost3", "Cost4", "DataA1",
			"DataA2", "DataA3", "DataA4", "targs1", "targs2", "targs3", "targs4", "BuffID1", "BuffID2", "BuffID3",
			"BuffID4", "Cost5" };
	private static final String NO_CELL = ".";
	private static final String FOUR_LEVELS = "Afou";
	private static final String ONE_LEVEL = "Aone";
	private static final String LONG_LEVELS = "Alon";
	private static final String BARE_LEVELS = "Abar";
	private static final String CUSTOM = "A000";

	private final War3ObjectDataChangeset changes = new War3ObjectDataChangeset('a');

	@TempDir
	File temp;

	private static String slk(final String[]... rows) {
		final StringBuilder text = new StringBuilder("ID;PWXL;N;E\r\nB;X").append(rows[0].length).append(";Y")
				.append(rows.length).append(";D0\r\n");
		for (int y = 0; y < rows.length; y++) {
			for (int x = 0; x < rows[y].length; x++) {
				if (NO_CELL.equals(rows[y][x])) {
					continue;
				}
				text.append(x == 0 ? "C;Y" + (y + 1) + ";X1" : "C;X" + (x + 1)).append(";K\"").append(rows[y][x])
						.append("\"\r\n");
			}
		}
		return text.append("E\r\n").toString();
	}

	private static String[] row(final String id, final String levels, final String numbers, final String targets,
			final String buffs, final String fifth) {
		final String all = id + ' ' + id + ' ' + levels + ' ' + numbers + ' ' + numbers + ' ' + targets + ' ' + buffs
				+ ' ' + fifth;
		return all.split(" ");
	}

	private static String[] meta(final String id, final String field, final String slk, final int index,
			final int repeat, final int data) {
		return new String[] { id, field, slk, "" + index, "" + repeat, "" + data };
	}

	private GameObject load(final String id) throws Exception {
		final String table = slk(COLUMNS, row(FOUR_LEVELS, "4", "10 20 30 40", "air air ground air,ground",
				"Bone Bone Bone Bfou", NO_CELL), row(ONE_LEVEL, "1", "10 - - -", "air - - -", "Bone - - -", NO_CELL),
				row(LONG_LEVELS, "6", "10 20 30 40", "air air air air", "Bone Bone Bone Bone", "77"),
				row(BARE_LEVELS, "3", "10 . . .", "air . . .", "Bone . . .", NO_CELL));
		final String metaTable = slk(new String[] { "ID", "field", "slk", "index", "repeat", "data" },
				meta("alev", "levels", "AbilityData", -1, 0, 0), meta("amcs", "Cost", "AbilityData", -1, 4, 0),
				meta("atar", "targs", "AbilityData", -1, 4, 0), meta("abuf", "BuffID", "AbilityData", -1, 4, 0),
				meta("Dat1", "Data", "AbilityData", -1, 4, 1), meta("Oth1", "Data", "AbilityData", -1, 4, 1),
				meta("atat", "TargetArt", "Profile", -1, 0, 0), meta("asat", "SpecialArt", "Profile", 0, 0, 0),
				meta("atp1", "Tip", "Profile", 0, 4, 0));
		final String text = "[" + FOUR_LEVELS + "]\r\nTargetArt=one.mdl,two.mdl\r\nSpecialArt=three.mdl,four.mdl\r\n"
				+ "Tip=First,Second,Third\r\n";
		final String[] files = { "UI/WorldEditGameStrings.txt", "[WorldEditStrings]\r\n", "Units/AbilityData.slk",
				table, "Units/AbilityMetaData.slk", metaTable, "Units/HumanAbilityFunc.txt", text };
		for (int i = 0; i < files.length; i += 2) {
			final File file = new File(this.temp, files[i]);
			Files.createDirectories(file.getParentFile().toPath());
			Files.write(file.toPath(), files[i + 1].getBytes(StandardCharsets.UTF_8));
		}
		final StandardObjectData data = new StandardObjectData(new FolderDataSource(this.temp.toPath()),
				GraphicsSet.CLASSIC, null);
		final WarcraftData abilities = data.getStandardAbilities();
		CollapsedObjectData.apply(data.getWorldEditStrings(), WorldEditorDataType.ABILITIES, abilities,
				data.getStandardAbilityMeta(), this.changes);
		return abilities.get(id);
	}

	private void change(final String base, final String id, final String field, final int level, final int data,
			final Object value) {
		final War3ID key = War3ID.fromString(id);
		ObjectDataChangeEntry entry = base.equals(id) ? this.changes.getOriginal().get(key)
				: this.changes.getCustom().get(key);
		if (entry == null) {
			entry = new ObjectDataChangeEntry(War3ID.fromString(base), key);
			(base.equals(id) ? this.changes.getOriginal() : this.changes.getCustom()).put(key, entry);
		}
		final Change change = new Change();
		change.setLevel(level);
		change.setDataptr(data);
		if (value instanceof Integer) {
			change.setVartype(War3ObjectDataChangeset.VAR_TYPE_INT);
			change.setLongval((Integer) value);
		}
		else {
			change.setVartype(War3ObjectDataChangeset.VAR_TYPE_STRING);
			change.setStrval((String) value);
		}
		entry.getChanges().add(War3ID.fromString(field), change);
	}

	private static String levels(final GameObject ability, final String field) {
		final StringBuilder values = new StringBuilder();
		for (int level = 1; level <= ability.getFieldValue("levels"); level++) {
			values.append(level == 1 ? "" : " ").append(ability.getFieldAsInteger(field + level, 0));
		}
		return values.toString();
	}

	@ParameterizedTest
	@CsvSource({ "0,10 20 30 40 40 40 40 40", "4,10 20 30 99 99 99 99 99", "5,10 20 30 40 99 99 99 99",
			"8,10 20 30 40 0 0 0 99" })
	void theLevelsAfterTheLastOneDescribedKeepItsValue(final int changedLevel, final String expected) throws Exception {
		for (final String id : new String[] { FOUR_LEVELS, CUSTOM }) {
			change(FOUR_LEVELS, id, "alev", 0, 0, 8);
			if (changedLevel > 0) {
				change(FOUR_LEVELS, id, "amcs", changedLevel, 0, 99);
				change(FOUR_LEVELS, id, "Dat1", changedLevel, 1, 99);
			}
		}
		for (final String id : new String[] { FOUR_LEVELS, CUSTOM }) {
			assertEquals(expected, levels(load(id), "Cost"), id);
			assertEquals(expected, levels(load(id), "DataA"), id);
		}
	}

	@Test
	void theLevelsAreRaisedWhereverTheMapListsThatChange() throws Exception {
		change(FOUR_LEVELS, CUSTOM, "amcs", 6, 0, 99);
		change(FOUR_LEVELS, CUSTOM, "alev", 0, 0, 7);
		assertEquals("10 20 30 40 0 99 99", levels(load(CUSTOM), "Cost"));
	}

	@Test
	void emptyColumnsStayEmpty() throws Exception {
		change(ONE_LEVEL, CUSTOM, "alev", 0, 0, 8);
		final GameObject ability = load(CUSTOM);
		assertEquals("10 0 0 0 0 0 0 0", levels(ability, "Cost"));
		assertEquals("10 0 0 0 0 0 0 0", levels(ability, "DataA"));
		assertEquals(EnumSet.noneOf(CTargetType.class), AbstractCAbilityTypeDefinition.getTargetsAllowed(ability, 8));
		assertEquals(War3ID.NONE, AbstractCAbilityTypeDefinition.getBuffId(ability, 8));
	}

	@Test
	void targetsAndBuffsOfAHighLevelAreThoseOfTheLastDescribedOne() throws Exception {
		change(FOUR_LEVELS, CUSTOM, "alev", 0, 0, 8);
		change(FOUR_LEVELS, CUSTOM, "atar", 4, 0, "structure");
		change(FOUR_LEVELS, CUSTOM, "abuf", 5, 0, "Bmap");
		final GameObject ability = load(CUSTOM);
		assertEquals(EnumSet.of(CTargetType.STRUCTURE),
				AbstractCAbilityTypeDefinition.getTargetsAllowed(ability, 4));
		assertEquals(EnumSet.of(CTargetType.STRUCTURE),
				AbstractCAbilityTypeDefinition.getTargetsAllowed(ability, 8));
		assertEquals(War3ID.fromString("Bmap"), AbstractCAbilityTypeDefinition.getBuffId(ability, 5));
		assertEquals(War3ID.fromString("Bmap"), AbstractCAbilityTypeDefinition.getBuffId(ability, 8));
	}

	/** The table names no area or targets after the first level, so the map's fifth level is all there is to go on. */
	@Test
	void aLevelSixteenStompKeepsTheValuesOfTheLastLevelsTheMapDescribes() throws Exception {
		change(BARE_LEVELS, CUSTOM, "alev", 0, 0, 16);
		for (int level = 1; level <= 5; level++) {
			change(BARE_LEVELS, CUSTOM, "amcs", level, 0, level * 100);
			change(BARE_LEVELS, CUSTOM, "Dat1", level, 1, level * 25);
			change(BARE_LEVELS, CUSTOM, "atar", level, 0, "ground");
		}
		final GameObject ability = load(CUSTOM);
		assertEquals("100 200 300 400 500 500 500 500 500 500 500 500 500 500 500 500", levels(ability, "Cost"));
		assertEquals("25 50 75 100 125 125 125 125 125 125 125 125 125 125 125 125", levels(ability, "DataA"));
		for (int level = 1; level <= 16; level++) {
			assertEquals(EnumSet.of(CTargetType.GROUND),
					AbstractCAbilityTypeDefinition.getTargetsAllowed(ability, level), "level " + level);
		}
	}

	@Test
	void aTablesOwnColumnsAboveTheFourthAreKept() throws Exception {
		assertEquals("10 20 30 40 77 0", levels(load(LONG_LEVELS), "Cost"));
		change(LONG_LEVELS, CUSTOM, "alev", 0, 0, 8);
		assertEquals("10 20 30 40 77 77 77 77", levels(load(CUSTOM), "Cost"));
		change(LONG_LEVELS, CUSTOM, "amcs", 2, 0, 5);
		assertEquals("10 5 30 40 77 77 77 77", levels(load(CUSTOM), "Cost"));
		change(LONG_LEVELS, LONG_LEVELS, "amcs", 1, 0, 5);
		assertEquals("5 20 30 40 77 77", levels(load(LONG_LEVELS), "Cost"));
	}

	@ParameterizedTest
	@ValueSource(strings = { "atat", "asat" })
	void artTheMapEmptiedIsNoArt(final String field) throws Exception {
		final String name = "atat".equals(field) ? "TargetArt" : "SpecialArt";
		assertEquals(2, load(FOUR_LEVELS).getFieldAsList(name).size());
		change(FOUR_LEVELS, CUSTOM, field, 0, 0, "");
		final GameObject ability = load(CUSTOM);
		assertEquals("", ability.getField(name));
		assertEquals("", String.join("", ability.getFieldAsList(name)));
	}

	@Test
	void artTheMapDoesNotNameIsTheStandardArt() throws Exception {
		change(FOUR_LEVELS, CUSTOM, "alev", 0, 0, 8);
		assertEquals(Arrays.asList("one.mdl", "two.mdl"), load(CUSTOM).getFieldAsList("TargetArt"));
	}

	@Test
	void aLevelAboveTheTextsReadsTheLastOne() throws Exception {
		change(FOUR_LEVELS, CUSTOM, "alev", 0, 0, 8);
		assertEquals("Third", load(CUSTOM).getFieldAsString("Tip", 6));
		change(FOUR_LEVELS, CUSTOM, "atp1", 8, 0, "Eighth");
		change(FOUR_LEVELS, CUSTOM, "atp1", 5, 0, "Fifth");
		final GameObject ability = load(CUSTOM);
		assertEquals(Arrays.asList("First", "Second", "Third", "Third", "Fifth", "Third", "Third", "Eighth"),
				ability.getFieldAsList("Tip"));
	}

	/** Targets and buffs of several names are lists, as a list and as a text, in a custom and a standard ability. */
	@Test
	void theLevelsAfterTheLastDescribedOneKeepItsWholeList() throws Exception {
		for (final String id : new String[] { FOUR_LEVELS, CUSTOM }) {
			change(FOUR_LEVELS, id, "alev", 0, 0, 7);
			change(FOUR_LEVELS, id, "abuf", 5, 0, "Bone,Bmap");
		}
		for (final String id : new String[] { FOUR_LEVELS, CUSTOM }) {
			final GameObject ability = load(id);
			for (int level = 5; level <= 7; level++) {
				assertEquals(Arrays.asList("air", "ground"), ability.getFieldAsList("targs" + level));
				assertEquals("air,ground", ability.getField("targs" + level));
				assertEquals(EnumSet.of(CTargetType.AIR, CTargetType.GROUND),
						AbstractCAbilityTypeDefinition.getTargetsAllowed(ability, level), id + " level " + level);
				assertEquals(Arrays.asList("Bone", "Bmap"), ability.getFieldAsList("BuffID" + level));
				assertEquals("Bone,Bmap", ability.getField("BuffID" + level));
				assertEquals(War3ID.fromString("Bone"), AbstractCAbilityTypeDefinition.getBuffId(ability, level));
			}
		}
	}

	@Test
	void aTextOfAVeryHighLevelIsReachedInOneStep() throws Exception {
		change(FOUR_LEVELS, CUSTOM, "atp1", 300_000, 0, "Highest");
		final GameObject ability = assertTimeoutPreemptively(Duration.ofSeconds(20), () -> load(CUSTOM));
		assertEquals("Second", ability.getField("Tip", 1));
		assertEquals("Third", ability.getField("Tip", 3));
		assertEquals("Third", ability.getField("Tip", 299_998));
		assertEquals("Highest", ability.getField("Tip", 299_999));
	}

	@Test
	void aVeryHighNumberOfLevelsCostsNothingForEmptyColumns() throws Exception {
		final LevelFieldNames names = new LevelFieldNames("Missing", false);
		final GameObject ability = load(FOUR_LEVELS);
		assertTimeoutPreemptively(Duration.ofSeconds(5), () -> ability.carryLastLevel("AbilityData", names,
				2_000_000_000, ability.getHighestNamedLevel()));
		assertEquals("", ability.getField("Missing1"));
	}

	@Test
	void theHashOfALevelIsThatOfItsName() {
		for (final boolean twoDigits : new boolean[] { false, true }) {
			final LevelFieldNames names = new LevelFieldNames("DataA", twoDigits);
			assertEquals(twoDigits ? "DataA07" : "DataA7", names.get(7));
			for (int level = 1; level <= 1200; level++) {
				assertEquals(StringKey.hashOf(names.get(level)), names.hash(level));
				assertEquals(level, LevelFieldNames.levelOf(names.get(level)));
			}
		}
	}

	@Test
	void aNegativeIndexDoesNotReplaceAValue() {
		final Element element = new Element("A000", new DataTable(null));
		element.setField("Cost", "10");
		assertThrows(ArrayIndexOutOfBoundsException.class, () -> element.setField("Cost", "20", -1));
		assertEquals("10", element.getField("Cost"));
		element.setField("Other", "20", -1);
		assertEquals("", element.getField("Other"));
	}

	@Test
	void aChangeOfANegativeLevelIsLeftOut() throws Exception {
		change(FOUR_LEVELS, CUSTOM, "atp1", -1, 0, "Broken");
		change(FOUR_LEVELS, CUSTOM, "atp1", 2, 0, "Changed");
		final GameObject ability = load(CUSTOM);
		assertEquals("First", ability.getField("Tip", 0));
		assertEquals("Changed", ability.getField("Tip", 1));
	}

	@Test
	void aRangeOfIndicesIsSetAsOneAfterTheOther() {
		for (int size = 0; size < 6; size++) {
			for (int from = 0; from < 7; from++) {
				for (int to = from; to < 9; to++) {
					final Element one = new Element("A000", new DataTable(null));
					final Element all = new Element("A000", new DataTable(null));
					for (int i = 0; i < size; i++) {
						one.setField("Tip", "t" + i, i);
						all.setField("Tip", "t" + i, i);
					}
					for (int i = from; i < to; i++) {
						one.setField("Tip", "x", i);
					}
					all.setFieldRange("Profile", "Tip", "x", from, to);
					assertEquals(one.getFieldAsList("Tip"), all.getFieldAsList("Tip"));
				}
			}
		}
	}
}
