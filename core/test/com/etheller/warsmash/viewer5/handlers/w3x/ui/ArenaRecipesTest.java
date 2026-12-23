package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class ArenaRecipesTest {
	private static final String SATANIC = "|cffffcc00Gives:|r|n+25 Strength|n+5 Armor|n|n|cffffcc00Requires:|r|n"
			+ "Helm of the Dominator - 1850 (Ancient of Wonders)|n2 x Mithril Hammers - 1610|n"
			+ "Boots of Speed or Gloves of Haste - 500|nRecipe - 1100|n|nTotal Cost: 6150";

	@Test
	void namesLoseVerbsHotkeysPricesAndColours() {
		assertEquals("Satanic", ArenaRecipes.name("Purchase |cffffcc00S|ratanic (|cffffcc00S|r) - 6150"));
		assertEquals("Vladmir's Offering", ArenaRecipes.name("Vladmir's Offering - 2075"));
		assertEquals("Footman", ArenaRecipes.name("Hire Footman [F]"));
	}

	@Test
	void twoBarsAreOne() {
		assertEquals("a|b\n|n |r x", ArenaRecipes.plain("a||b|n||n ||r |cffff0000x|r"));
	}

	@Test
	void requiresListsPartsWithCountsAlternativesCostsAndShops() {
		final List<ArenaRecipes.Part> parts = ArenaRecipes.parts(SATANIC);
		assertEquals(4, parts.size());
		assertEquals("Helm of the Dominator", parts.get(0).names[0]);
		assertEquals(1850, parts.get(0).cost);
		assertEquals("Ancient of Wonders", parts.get(0).shop);
		assertEquals(2, parts.get(1).count);
		assertArrayEquals(new String[] { "Boots of Speed", "Gloves of Haste" }, parts.get(2).names);
		assertNull(parts.get(3).shop);
		assertEquals(List.of("+25 Strength", "+5 Armor"), ArenaRecipes.gives(SATANIC));
	}

	@Test
	void aTipWithoutRequiresHasNoTree() {
		assertTrue(ArenaRecipes.parts("Gives +3 armor.").isEmpty());
		assertTrue(ArenaRecipes.parts(null).isEmpty());
	}

	@Test
	void pluralNamesFindTheirSingularGoods() {
		final Map<String, String> byKey = new HashMap<>();
		byKey.put(ArenaRecipes.key("Mithril Hammer"), "hammer");
		assertEquals("hammer", ArenaRecipes.find(byKey, "Mithril  Hammers"));
		assertEquals("hammer", ArenaRecipes.find(byKey, "mithril hammer"));
	}

	@Test
	void aShopPriceIsReadFromTheTip() {
		assertEquals(2075, ArenaShopWindow.tipCost("Vladmir's Offering - 2075"));
		assertEquals(-1, ArenaShopWindow.tipCost("Courier"));
	}

	@Test
	void theSummaryIsTheFirstLineWithText() {
		assertEquals("Increases attack speed.", ArenaRecipes.firstLine("|n  |n|cffffcc00Increases attack speed.|r|nMore"));
		assertNull(ArenaRecipes.firstLine("|n |n"));
		assertNull(ArenaRecipes.firstLine(null));
	}
}
