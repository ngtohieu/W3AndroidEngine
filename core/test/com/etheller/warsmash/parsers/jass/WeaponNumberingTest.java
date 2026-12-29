package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class WeaponNumberingTest {
	@Test
	void aMapOfTheClassicEditorCountsWeaponsFromOne() {
		assertEquals(0, CustomMapNatives.weaponListIndex(1, 25));
		assertEquals(-1, CustomMapNatives.weaponListIndex(0, 25));
		assertEquals(0, CustomMapNatives.weaponListIndex(1, 28));
	}

	@Test
	void aMapSavedByTheNewerGameCountsWeaponsFromZero() {
		assertEquals(0, CustomMapNatives.weaponListIndex(0, 31));
		assertEquals(1, CustomMapNatives.weaponListIndex(1, 39));
	}
}
