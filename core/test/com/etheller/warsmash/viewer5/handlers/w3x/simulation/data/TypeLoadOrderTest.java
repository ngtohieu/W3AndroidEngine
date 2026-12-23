package com.etheller.warsmash.viewer5.handlers.w3x.simulation.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.item.CItemTypeJass;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.StandardObjectData.WarcraftData;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;

/**
 * What a script or a random choice is answered does not depend on which types were made before: a computer makes the
 * types its own player looks at, and a game over a network has to stay the same on all of them.
 */
class TypeLoadOrderTest {
	/** ngno and hgho fall into the same place of a hash table, where the one made first comes first. */
	private static final String[] SHARED = { "hfoo", "hkni", "nfro", "ngno" };

	private static DataTable table(final String txt) throws IOException {
		final DataTable table = new DataTable(null);
		table.readTXT(new ByteArrayInputStream(txt.getBytes(StandardCharsets.UTF_8)), true);
		return table;
	}

	private static CUnitData units() throws IOException {
		final StringBuilder names = new StringBuilder();
		final StringBuilder balance = new StringBuilder();
		for (final String id : SHARED) {
			names.append('[').append(id).append("]\nname=shared\ntilesets=\"A,L\"\n");
			balance.append('[').append(id).append("]\nHP=1\n");
		}
		names.append("[hgho]\nname=Ghost\n[hnew]\nname=newer\nversion=1\n[hold]\nname=NEWER\n");
		balance.append("[hgho]\nHP=1\n[hnew]\nHP=1\n[hold]\nHP=1\n");
		final WarcraftData data = new WarcraftData(null);
		data.add(table(names.toString()), "UnitUI", true);
		data.add(table(balance.toString()), "UnitBalance", true);
		return new CUnitData(null, data, null, new CUpgradeData(null, new WarcraftData(null), null, 0),
				new CPathingTextures(null), 0, 0);
	}

	private static War3ID id(final String id) {
		return War3ID.fromString(id);
	}

	/** The last of the shared types in the order of the data, which is the order the types are made in ahead. */
	private static War3ID lastShared(final CUnitData units) {
		War3ID last = null;
		for (final CUnitType type : new ArrayList<>(units.getAllUnitTypesLightweight())) {
			units.getUnitType(type.getTypeId());
		}
		for (final String key : data(units).keySet()) {
			if (Arrays.asList(SHARED).contains(key)) {
				last = id(key);
			}
		}
		return last;
	}

	private static com.etheller.warsmash.units.ObjectData data(final CUnitData units) {
		return (com.etheller.warsmash.units.ObjectData) com.etheller.warsmash.testing.TestObjects.get(units, "unitData");
	}

	@Test
	void aSharedLegacyNameIsTheSameTypeWhateverWasMadeBefore() throws IOException {
		final War3ID expected = lastShared(units());
		final List<String> order = new ArrayList<>(Arrays.asList(SHARED));
		for (int turn = 0; turn < SHARED.length; turn++) {
			final CUnitData units = units();
			for (final String made : order) {
				units.getUnitType(id(made));
			}
			assertEquals(expected, units.getUnitTypeByJassLegacyName("shared").getTypeId(), "made in the order " + order);
			Collections.rotate(order, 1);
		}
		assertEquals(expected, units().getUnitTypeByJassLegacyName("shared").getTypeId(), "none made before");
	}

	@Test
	void aNameInOtherLettersAndOneTheMapVersionHidesAreAnsweredAsWithAllTypesMade() throws IOException {
		final CUnitData units = units();
		assertEquals(id("hgho"), units.getUnitTypeByJassLegacyName("gHOST").getTypeId());
		assertEquals(id("hgho"), units.getUnitTypeByJassLegacyName("Ghost").getTypeId());
		assertEquals(id("hold"), units.getUnitTypeByJassLegacyName("NEWER").getTypeId());
		assertNull(units.getUnitTypeByJassLegacyName("nobody"));
		assertNull(units.getUnitTypeByJassLegacyName(null));
	}

	@Test
	void theOrderAndTheTilesetsOfAllTypesDoNotDependOnWhatWasMadeBefore() throws IOException {
		final List<String> expected = allTypes(units());
		final List<String> ids = new ArrayList<>(data(units()).keySet());
		final Random random = new Random(5);
		for (int i = 0; i < 20; i++) {
			Collections.shuffle(ids, random);
			final CUnitData units = units();
			for (final String made : ids.subList(0, i % ids.size())) {
				units.getUnitType(id(made));
			}
			assertEquals(expected, allTypes(units), "made before: " + ids.subList(0, i % ids.size()));
		}
	}

	private static List<String> allTypes(final CUnitData units) {
		while (!units.scanUnitTypesLightweightFor(0)) {
			// one type a turn, as a slow loading step makes them
		}
		final List<String> types = new ArrayList<>();
		for (final CUnitType type : units.getAllUnitTypesLightweight()) {
			types.add(type.getTypeId() + " " + type.getTilesets());
		}
		return types;
	}

	@Test
	void anItemTheMapVersionHidesIsNoRandomChoiceOnceItWasCreated() throws IOException {
		final WarcraftData data = new WarcraftData(null);
		data.add(table("[rat6]\nLevel=1\noldLevel=1\npickRandom=1\nclass=Permanent\n"
				+ "[rnew]\nLevel=1\noldLevel=1\npickRandom=1\nclass=Permanent\nversion=1\n"), "ItemData", true);
		final CItemData items = new CItemData(data, 0);
		assertEquals(id("rnew"), items.create(null, id("rnew"), 0, 0, 1).getTypeId());
		assertEquals(1, items.getAllItemTypes().size());
		for (int seed = 0; seed < 20; seed++) {
			assertEquals(id("rat6"), items.chooseRandomItem(1, new Random(seed)));
		}
	}

	private static void assertChoices(final CItemData items, final CItemTypeJass itemClass, final int level,
			final String... expected) {
		final java.util.Set<War3ID> chosen = new java.util.HashSet<>();
		final Random random = new Random(1);
		for (int i = 0; i < 200; i++) {
			chosen.add(items.chooseRandomItem(itemClass, level, random));
		}
		final java.util.Set<War3ID> wanted = new java.util.HashSet<>();
		for (final String id : expected) {
			wanted.add(id(id));
		}
		assertEquals(wanted, chosen, itemClass + " " + level);
	}

	@Test
	void anyClassIsPickedByTheLevelAndTheUnknownOneByTheOldLevel() throws IOException {
		final WarcraftData data = new WarcraftData(null);
		data.add(table("[iper]\nLevel=3\noldLevel=1\npickRandom=1\nclass=Permanent\n"
				+ "[icha]\nLevel=3\noldLevel=5\npickRandom=1\nclass=Charged\n"
				+ "[inot]\nLevel=3\noldLevel=3\npickRandom=0\nclass=Charged\n"
				+ "[iart]\nLevel=6\noldLevel=3\npickRandom=1\nclass=Artifact\n"), "ItemData", true);
		final CItemData items = new CItemData(data, 0);
		assertChoices(items, CItemTypeJass.ANY, 3, "iper", "icha");
		assertChoices(items, CItemTypeJass.UNKNOWN, 3, "iart");
		assertChoices(items, CItemTypeJass.CHARGED, 3, "icha");
		assertChoices(items, CItemTypeJass.ANY, -1, "iper", "icha", "iart");
		assertChoices(items, CItemTypeJass.UNKNOWN, -1, "iper", "icha", "iart");
		assertChoices(items, CItemTypeJass.ARTIFACT, -1, "iart");
		assertNull(items.chooseRandomItem(CItemTypeJass.UNKNOWN, 6, new Random(1)));
		assertNull(items.chooseRandomItem(CItemTypeJass.ANY, 4, new Random(1)));
		assertNull(items.chooseRandomItem(-1, new Random(1)), "without a class -1 is a level no item has");
	}
}
