package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.AreaSpellGame;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.template.CAbilityAbilityBuilderStatPassiveTemplate;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.template.DataFieldLetter;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.template.StatBuffFromDataField;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.template.StatBuffType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.types.impl.CAbilityTypeAbilityBuilderLevelData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CAbilityData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuffType;

/** A passive attack bonus whose levels differ in value, in the attacks they are for and in flat or percent. */
class StatPassiveLevelTest {
	private static final War3ID ID = War3ID.fromString("Atst");
	/** Value, melee, ranged, percent. */
	private static final String[][] LEVELS = { { "10", "1", "1", "0" }, { "25", "1", "1", "0" },
			{ "7", "1", "0", "0" }, { "8", "0", "1", "0" }, { "9", "0", "0", "0" }, { "3", "1", "1", "1" },
			{ "5", "1", "1", "1" } };
	private static final float[][] EXPECTED = { { 10, 10, 0, 0 }, { 25, 25, 0, 0 }, { 7, 0, 0, 0 }, { 0, 8, 0, 0 },
			{ 0, 0, 0, 0 }, { 0, 0, 3, 3 }, { 0, 0, 5, 5 } };

	private final ProductionTestGame game = ProductionTestGame.create();
	private final CUnit unit = this.game.addUnit(ProductionTestGame.FOOTMAN);

	StatPassiveLevelTest() {
		this.unit.setUnitSpecificAttacks(new ArrayList<>());
		final CAbilityData abilityData = TestObjects.allocate(CAbilityData.class);
		TestObjects.set(abilityData, "aliasToAbilityType", new HashMap<>());
		TestObjects.set(abilityData, "abilityData",
				AreaSpellGame.table("[Axxx]\ncode=Axxx\n"));
		TestObjects.set(this.game, "abilityData", abilityData);
	}

	private static CAbilityAbilityBuilderStatPassiveTemplate passive() {
		final StatBuffFromDataField parsed = TestObjects.allocate(StatBuffFromDataField.class);
		TestObjects.set(parsed, "type", StatBuffType.ATK);
		TestObjects.set(parsed, "dataField", DataFieldLetter.A);
		TestObjects.set(parsed, "targetMeleeField", DataFieldLetter.B);
		TestObjects.set(parsed, "targetRangeField", DataFieldLetter.C);
		TestObjects.set(parsed, "percentageBooleanField", DataFieldLetter.D);
		final List<CAbilityTypeAbilityBuilderLevelData> levels = new ArrayList<>();
		for (final String[] data : LEVELS) {
			levels.add(new CAbilityTypeAbilityBuilderLevelData(EnumSet.noneOf(CTargetType.class), 0, 0, 0, 0, 0, 0,
					Collections.<War3ID>emptyList(), Collections.<War3ID>emptyList(), 0, List.of(data), null,
					Collections.emptyList()));
		}
		return new CAbilityAbilityBuilderStatPassiveTemplate(1, ID, ID, levels, new HashMap<>(), List.of(parsed));
	}

	private void assertBonus(final String message, final float... expected) {
		final NonStackingStatBuffType[] types = { NonStackingStatBuffType.MELEEATK, NonStackingStatBuffType.RNGDATK,
				NonStackingStatBuffType.MELEEATKPCT, NonStackingStatBuffType.RNGDATKPCT };
		for (int i = 0; i < types.length; i++) {
			int count = 0;
			for (final List<?> held : this.unit.nonStackingStatBuffs.get(types[i]).values()) {
				count += held.size();
			}
			assertEquals(expected[i], this.unit.nonStackingStatBuffs.sum(types[i], 0), message + types[i]);
			assertEquals(expected[i] == 0 ? 0 : 1, count, message + types[i]);
		}
	}

	@Test
	void everyLevelGivesItsOwnBonusWhateverLevelWasBefore() {
		for (int from = 1; from <= LEVELS.length; from++) {
			for (int to = 1; to <= LEVELS.length; to++) {
				final String message = from + " to " + to + " ";
				final CAbilityAbilityBuilderStatPassiveTemplate ability = passive();
				ability.setLevel(this.game, this.unit, from);
				this.unit.add(this.game, ability);
				assertBonus(message, EXPECTED[from - 1]);
				ability.setLevel(this.game, this.unit, to);
				assertBonus(message, EXPECTED[to - 1]);
				this.unit.remove(this.game, ability);
				assertBonus(message, 0, 0, 0, 0);
			}
		}
	}

	@Test
	void aLevelSetAfterTheAbilityIsGoneGivesNothing() {
		final CAbilityAbilityBuilderStatPassiveTemplate ability = passive();
		this.unit.add(this.game, ability);
		this.unit.remove(this.game, ability);
		ability.setLevel(this.game, this.unit, 3);
		assertBonus("", 0, 0, 0, 0);
	}
}
