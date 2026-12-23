package com.etheller.warsmash.units;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.units.StandardObjectData.WarcraftData;
import com.etheller.warsmash.util.StringBundle;

/** "Hpal" and "hpal" are two objects; a name in no object's case still finds the one there is. */
class IdsInDifferentCaseTest {
	private static DataTable text(final String... files) throws IOException {
		final DataTable table = new DataTable(StringBundle.EMPTY);
		for (final String file : files) {
			table.readTXT(new ByteArrayInputStream(file.getBytes(StandardCharsets.UTF_8)), true);
		}
		return table;
	}

	private static DataTable slk(final String text) throws IOException {
		final DataTable table = new DataTable(StringBundle.EMPTY);
		table.readSLK(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)));
		return table;
	}

	private static WarcraftData units(final DataTable profile, final DataTable balance) {
		final WarcraftData data = new WarcraftData(null);
		data.add(profile, "Profile", false);
		data.add(balance, "UnitBalance", true);
		return data;
	}

	private static String read(final WarcraftData data, final String id) {
		final GameObject unit = data.get(id);
		return unit.getId() + ":" + unit.getField("Name") + ":" + unit.getField("HP");
	}

	@Test
	void aCustomUnitDoesNotReplaceTheOneItsIdDiffersFromInCase() throws IOException {
		final WarcraftData data = units(text("[Hpal]\nName=Paladin\n[hfoo]\nName=Footman\n"),
				text("[Hpal]\nHP=100\n[hfoo]\nHP=420\n"));
		data.cloneUnit("hfoo", "hpal");
		data.get("hpal").setField("UnitBalance", "HP", "7");
		data.get("hpal").setField("Profile", "Name", "Guard", 0);
		data.dropRowsWithoutObject();
		data.compactFields();
		assertEquals("Hpal:Paladin:100", read(data, "Hpal"));
		assertEquals("hpal:Guard:7", read(data, "hpal"));
		assertEquals("Hpal:Paladin:100", read(data, "HPAL"));
		assertEquals("hfoo:Footman:420", read(data, "HFOO"));
		assertEquals(Set.of("Hpal", "hpal", "hfoo"), data.keySet());
		data.cloneUnit("hpal", "HPAL");
		assertEquals("HPAL:Guard:7", read(data, "HPAL"));
	}

	@Test
	void rowsOfOneTableThatDifferInCaseAreTwoUnits() throws IOException {
		for (final String balance : new String[] {
				"ID;PWXL;N;E\nB;X2;Y3;D0\nC;Y1;X1;K\"unitID\"\nC;X2;K\"HP\"\nC;Y2;X1;K\"Hpal\"\nC;X2;K100\n"
						+ "C;Y3;X1;K\"hpal\"\nC;X2;K7\nE\n",
				"ID;PWXL;N;E\nB;X2;Y3;D0\nC;Y1;X1;K\"unitID\"\nC;X2;K\"HP\"\nC;Y2;X2;K100\nC;X1;K\"Hpal\"\n"
						+ "C;Y3;X2;K7\nC;X1;K\"hpal\"\nE\n" }) {
			final WarcraftData data = units(text("[Hpal]\nName=Paladin\n", "[hpal]\nName=Guard\n[Hpal]\nTip=Train\n"),
					slk(balance));
			assertEquals(Set.of("Hpal", "hpal"), data.keySet());
			assertEquals("hpal::7", read(data, "hpal"));
			assertEquals("Train", data.get("Hpal").getField("Tip"));
			assertEquals("100", data.get("Hpal").getField("HP"));
		}
	}

	@Test
	void theRowOfAnotherUnitIsNotReadForOneWithoutARow() throws IOException {
		final WarcraftData data = units(text("[Hpal]\nName=Paladin\n"), text("[Hpal]\nHP=100\n[hpal]\nHP=7\n"));
		assertEquals("hpal::7", read(data, "hpal"));
		assertNull(data.get("hpal").getTextFileName());
		data.inheritFrom("hpal", "Hpal");
		assertEquals("hpal:Paladin:7", read(data, "hpal"));
	}

	@Test
	void tablesThatWriteOneIdInDifferentCasesMeanOneUnit() throws IOException {
		final WarcraftData data = units(text("[HPAL]\nName=Paladin\n", "[hpal]\nTip=Train\n"), text("[Hpal]\nHP=100\n"));
		assertEquals(Set.of("Hpal"), data.keySet());
		assertEquals("Hpal:Paladin:100", read(data, "hpal"));
		assertEquals("Train", data.get("Hpal").getField("Tip"));
	}

	@Test
	void theLevelsOfOneAreNotThoseOfTheOther() throws IOException {
		final WarcraftData data = units(text("[Hpal]\nName=Paladin\n"),
				text("[Hpal]\nHP=100\nCost7=1\n[hpal]\nHP=7\nCost2=1\n"));
		assertEquals(7, data.get("Hpal").getHighestNamedLevel());
		assertEquals(2, data.get("hpal").getHighestNamedLevel());
		data.get("hpal").setFieldRange("UnitBalance", "HP", "9", 0, 3);
		assertEquals("[9, 9, 9]", data.get("hpal").getFieldAsList("HP").toString());
		assertEquals("[100]", data.get("Hpal").getFieldAsList("HP").toString());
	}

	@Test
	void twoSpellingsOfTheOneAbilityThereIsAreJoined() throws IOException {
		final DataTable profile = text("[AChV]\nArt=Wave\n", "[AChv]\nName=Healing Wave\n",
				"[AChV]\nHotkey=V\n[AChv]\nskinnableID=AOhw\n");
		final DataTable abilities = text("[AChv]\nHP=1\n");
		profile.joinTwins(abilities);
		final WarcraftData data = new WarcraftData(null);
		data.add(profile, "Profile", false);
		data.add(abilities, "AbilityData", true);
		assertEquals(1, data.keySet().size());
		final GameObject wave = data.get("AChv");
		assertEquals("Wave:Healing Wave:V:AOhw", wave.getField("Art") + ":" + wave.getField("Name") + ":"
				+ wave.getField("Hotkey") + ":" + wave.getField("skinnableID"));
	}

	@Test
	void spellingsOfTwoObjectsStayApart() throws IOException {
		final DataTable profile = text("[Hpal]\nName=Paladin\n[hpal]\nName=Guard\n");
		profile.joinTwins(text("[Hpal]\nHP=100\n[hpal]\nHP=7\n"));
		assertEquals("Paladin", profile.get("Hpal").getField("Name"));
		assertEquals("Guard", profile.get("hpal").getField("Name"));
	}
}
