package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RestoredSelectionTest {
	private final Map<Integer, String> units = new HashMap<>();

	@BeforeEach
	void makeUnits() {
		this.units.put(7, "footman");
		this.units.put(3, "hero");
		this.units.put(5, "dead rifleman");
		this.units.put(9, "priest");
	}

	private List<String> restore(final int... handleIds) {
		return MeleeUI.unitsOf(handleIds, this.units::get, unit -> !unit.startsWith("dead"));
	}

	@Test
	void theOrderOfTheSavedSelectionIsKept() {
		assertEquals(Arrays.asList("priest", "hero", "footman"), restore(9, 3, 7));
	}

	@Test
	void deadAndMissingUnitsAreSkipped() {
		assertEquals(Arrays.asList("hero", "footman"), restore(3, 5, 4, 7));
	}

	@Test
	void aSecondRestoreGivesTheSameSelection() {
		assertEquals(restore(9, 5, 3), restore(9, 3));
		assertEquals(restore(9, 5, 3), restore(9, 5, 3));
	}

	@Test
	void theRestoredSelectionIsSilent() {
		assertEquals(MeleeUIInput.SelectionSound.NONE, MeleeUIInput.selectionSound(true, true));
		assertEquals(MeleeUIInput.SelectionSound.NONE, MeleeUIInput.selectionSound(true, false));
		assertEquals(MeleeUIInput.SelectionSound.VOICE, MeleeUIInput.selectionSound(false, true));
		assertEquals(MeleeUIInput.SelectionSound.CLICK, MeleeUIInput.selectionSound(false, false));
	}

	@Test
	void anEmptySelectionStaysEmpty() {
		assertEquals(Collections.emptyList(), restore());
		assertEquals(Collections.emptyList(), MeleeUI.unitsOf(null, this.units::get, unit -> true));
	}
}
