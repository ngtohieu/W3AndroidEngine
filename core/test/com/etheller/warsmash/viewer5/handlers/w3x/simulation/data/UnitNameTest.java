package com.etheller.warsmash.viewer5.handlers.w3x.simulation.data;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.units.StandardObjectData.WarcraftData;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;

/** A unit type's name comes from the text files; the name column of UnitUI.slk is only its legacy name. */
class UnitNameTest {
	private static DataTable table(final String txt) throws IOException {
		final DataTable table = new DataTable(null);
		table.readTXT(new ByteArrayInputStream(txt.getBytes(StandardCharsets.UTF_8)), true);
		return table;
	}

	private static WarcraftData data() throws IOException {
		final WarcraftData data = new WarcraftData(null);
		data.add(table("[hfoo]\nName=Footman\n[hkni]\nTip=Train a knight\n"), "Profile", false);
		data.add(table("[hfoo]\nname=footman\n[hkni]\nname=knight\n[hrif]\nname=rifleman\n"), "UnitUI", true);
		return data;
	}

	private static CUnitType type(final WarcraftData data, final String id) {
		final CUnitData units = new CUnitData(null, data, null, null, null, 1, 1);
		return (CUnitType) com.etheller.warsmash.testing.TestObjects.call(units, "parseUnitType",
				new Class<?>[] { War3ID.class, com.etheller.warsmash.util.ArgbImage.class, GameObject.class },
				War3ID.fromString(id), null, data.get(id));
	}

	@Test
	void theTextFilesNameTheUnit() throws IOException {
		assertEquals("Footman", type(data(), "hfoo").getName());
		assertEquals("footman", type(data(), "hfoo").getLegacyName());
	}

	@Test
	void aUnitTheTextFilesGiveNoNameHasTheDefaultText() throws IOException {
		assertEquals("Default string", type(data(), "hkni").getName());
		assertEquals("Default string", type(data(), "hrif").getName());
		assertEquals("knight", type(data(), "hkni").getLegacyName());
	}

	@Test
	void aNameTheMapGivesIsUsed() throws IOException {
		final WarcraftData data = data();
		data.cloneUnit("hkni", "h000");
		assertEquals("Default string", type(data, "h000").getName());
		data.get("h000").setField("Profile", "Name", "Champion");
		assertEquals("Champion", type(data, "h000").getName());
	}

	/** A player's screen makes types too, so what a script gets for a name must not depend on the types there are. */
	@Test
	void aLegacyNameMeansTheSameTypeWhateverTypesWereMade() throws IOException {
		final WarcraftData data = data();
		data.add(table("[n000]\nname=Guard\n[N000]\nname=guard\n[n001]\nname=GUARD\n"), "UnitUI", true);
		for (final String name : new String[] { "Guard", "guard", "GUARD", "gUARD", "footman", "none" }) {
			final CUnitType asked = units(data).getUnitTypeByJassLegacyName(name);
			for (final String made : new String[] { "n000", "N000", "n001", "hfoo" }) {
				final CUnitData units = units(data);
				units.getUnitType(War3ID.fromString(made));
				final CUnitType then = units.getUnitTypeByJassLegacyName(name);
				assertEquals(asked == null ? null : asked.getTypeId(), then == null ? null : then.getTypeId(),
						name + " after " + made);
			}
		}
		assertEquals("n001", units(data).getUnitTypeByJassLegacyName("GUARD").getTypeId().toString());
	}

	private static CUnitData units(final WarcraftData data) {
		return new CUnitData(null, data, null, null, new CPathingTextures(null), 1, 1);
	}
}
