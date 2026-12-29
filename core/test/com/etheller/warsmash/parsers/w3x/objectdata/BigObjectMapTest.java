package com.etheller.warsmash.parsers.w3x.objectdata;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.units.ObjectData;
import com.etheller.warsmash.units.StandardObjectData.WarcraftData;

/** The object data of a map with many changed objects: every value, and what is kept of them once. */
class BigObjectMapTest {
	@TempDir
	Path folder;

	private Warcraft3MapRuntimeObjectData load() throws Exception {
		new BigObjectMap().write(this.folder);
		return Warcraft3MapRuntimeObjectData.load(new FolderDataSource(this.folder), true);
	}

	/** Every field of every object in each way it can be read. */
	static String digest(final ObjectData data) {
		long digest = 17;
		int fields = 0;
		final TreeSet<String> ids = new TreeSet<>(data.keySet());
		for (final String id : ids) {
			final GameObject object = data.get(id);
			digest = (digest * 31) + id.hashCode();
			for (final String field : new TreeSet<>(object.keySet())) {
				fields++;
				digest = (digest * 1000003) + field.hashCode();
				digest = (digest * 1000003) + new ArrayList<>(object.getFieldAsList(field)).hashCode();
				digest = (digest * 1000003) + object.getField(field).hashCode();
				digest = (digest * 1000003) + object.getField(field, 1).hashCode();
				digest = (digest * 1000003) + object.getFieldValue(field);
				digest = (digest * 1000003) + Float.floatToIntBits(object.getFieldFloatValue(field));
			}
			digest = (digest * 31) + String.valueOf(object.getLegacyName()).hashCode();
			digest = (digest * 31) + object.getName().hashCode();
		}
		return ids.size() + " objects, " + fields + " fields, " + Long.toHexString(digest);
	}

	/**
	 * The numbers are those of the loading that kept every object's changes, names and values apart; the abilities are
	 * from after the levels above the fourth got the values of the standard fourth one.
	 */
	@Test
	void everyFieldHasItsValue() throws Exception {
		final Warcraft3MapRuntimeObjectData data = load();
		final List<String> digests = new ArrayList<>();
		for (final ObjectData kind : new ObjectData[] { data.getUnits(), data.getItems(), data.getDestructibles(),
				data.getDoodads(), data.getAbilities(), data.getBuffs(), data.getUpgrades() }) {
			digests.add(digest(kind));
		}
		assertEquals(String.join("\n","83 objects, 5727 fields, cd08bc09aac4e1c7",
				"74 objects, 1702 fields, 99e0140c581f5cc6",
				"67 objects, 1407 fields, b692878fe5c49acd",
				"66 objects, 1396 fields, 4ca99ba958106108",
				"152 objects, 10220 fields, ac403f59137cf78c",
				"69 objects, 768 fields, ad2819180f5f1737",
				"64 objects, 1223 fields, 83a3d9bdb66a3a35"),
				String.join("\n", digests));
	}

	private static Object fields(final ObjectData data, final String table, final String id) {
		return TestObjects.get(((WarcraftData) data).getTable(table).get(id), "fields");
	}

	@Test
	void theNamesOfATablesColumnsAndTheRowsNobodyChangedAreKeptOnce() throws Exception {
		final Warcraft3MapRuntimeObjectData data = load();
		final ObjectData units = data.getUnits();
		final Object base = fields(units, "UnitBalance", "h005");
		final Object custom = fields(units, "UnitBalance", "u005");
		assertSame(TestObjects.get(base, "keys"), TestObjects.get(custom, "keys"));
		assertNotSame(TestObjects.get(base, "values"), TestObjects.get(custom, "values"));
		assertSame(TestObjects.get(fields(data.getBuffs(), "AbilityData", "B003"), "values"),
				TestObjects.get(fields(data.getBuffs(), "AbilityData", "C003"), "values"));

		// a field set later is that object's alone
		units.get("u005").setField("UnitBalance", "HP", "1");
		units.get("u005").setField("UnitBalance", "added", "2");
		data.getBuffs().get("C003").setField("AbilityData", "race", "orc");
		assertEquals("425", units.get("h005").getField("HP"));
		assertEquals("", units.get("h005").getField("added"));
		assertEquals("human", data.getBuffs().get("B003").getField("race"));
		assertEquals("orc", data.getBuffs().get("C003").getField("race"));
	}
}
