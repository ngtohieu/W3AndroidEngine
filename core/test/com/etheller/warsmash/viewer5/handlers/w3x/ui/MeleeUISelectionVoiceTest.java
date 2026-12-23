package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilityNeutralBuilding;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUnitRace;

class MeleeUISelectionVoiceTest {
	private static final int NEUTRAL_PASSIVE = 27;

	private static boolean voiced(final int owner, final int local, final boolean shared, final CUnit unit) {
		return MeleeUIInput.isSelectionVoiced(owner, local, NEUTRAL_PASSIVE + 1, shared,
				(owner == NEUTRAL_PASSIVE) && MeleeUIInput.neutralAnswers(unit));
	}

	private static CUnit unit(final CUnitRace race, final boolean shop) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "unitRace", race);
		final CUnit unit = TestObjects.allocate(CUnit.class);
		TestObjects.set(unit, "unitType", type);
		final List<CAbility> abilities = new ArrayList<>();
		if (shop) {
			final War3ID id = War3ID.fromString("Aneu");
			abilities.add(new CAbilityNeutralBuilding(5, id, id, 600, 4, true, true, false));
		}
		TestObjects.set(unit, "abilities", abilities);
		return unit;
	}

	@Test
	void ownUnitsAnswerTheirSelection() {
		assertTrue(voiced(3, 3, false, unit(CUnitRace.HUMAN, false)));
	}

	@Test
	void shopsAndCrittersOfNeutralPassiveAnswer() {
		// A shop Neutral Passive owns answers whatever race the map gave it.
		assertTrue(voiced(NEUTRAL_PASSIVE, 0, false, unit(CUnitRace.OTHER, true)));
		assertTrue(voiced(NEUTRAL_PASSIVE, 0, false, unit(CUnitRace.HUMAN, true)));
		assertTrue(voiced(NEUTRAL_PASSIVE, 0, false, unit(CUnitRace.CRITTERS, false)));
	}

	@Test
	void otherUnitsOfNeutralPassiveOnlyClick() {
		assertFalse(voiced(NEUTRAL_PASSIVE, 0, false, unit(CUnitRace.OTHER, false)));
		assertFalse(voiced(NEUTRAL_PASSIVE, 0, false, unit(CUnitRace.HUMAN, false)));
		assertTrue(voiced(NEUTRAL_PASSIVE, 0, true, unit(CUnitRace.HUMAN, false)));
	}

	@Test
	void unitsOfOtherPlayersStaySilent() {
		for (final int owner : new int[] { 1, 24, 15 }) {
			assertFalse(voiced(owner, 0, false, unit(CUnitRace.CRITTERS, true)));
		}
	}

	@Test
	void unitsOfAPlayerSharingControlAnswerTheirSelection() {
		assertTrue(voiced(15, 0, true, unit(CUnitRace.HUMAN, false)));
	}
}
