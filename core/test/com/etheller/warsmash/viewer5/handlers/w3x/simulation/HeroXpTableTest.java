package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

import org.junit.jupiter.api.Test;

class HeroXpTableTest {
	@Test
	void fractionsOfTheFactorsCountAndEachEntryIsCutToAWholeNumber() {
		assertArrayEquals(new int[] { 200, 450, 862 },
				CGameplayConstants.parseHeroXpTable("200", 1.5f, 37.5f, 37.5f, 3));
		assertArrayEquals(new int[] { 200, 500, 900, 1400 },
				CGameplayConstants.parseHeroXpTable("200", 1, 100, 0, 4));
	}
}
