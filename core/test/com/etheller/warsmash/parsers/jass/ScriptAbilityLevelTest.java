package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.AreaSpellGame;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CLevelingAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CAbilityData;

class ScriptAbilityLevelTest {
	private static final War3ID ID = War3ID.fromString("A000");

	@Test
	void aLevelSetByAScriptBringsItsNumbers() {
		for (final String code : new String[] { "AEim", "Apxf", "Abli", "Acar", "Abun", "Amtc", "Aloa", "Adro" }) {
			final CAbilityData data = new CAbilityData(AreaSpellGame.table("[A000]\ncode=" + code + "\nlevels=3\n"
					+ "targs1=ground\ntargs2=ground\ntargs3=ground\nArea1=10\nArea2=20\nArea3=30\n"
					+ "UnitID1=hfoo\nUnitID2=hfoo\nUnitID3=hfoo\nRng1=10\nRng2=20\nRng3=30\nBuffID1=B000\nBuffID2=B001\nBuffID3=B002\n"
					+ "Dur1=1\nDur2=2\nDur3=3\nCool1=1\nCool2=1\nCool3=1\n"), 1, List.of());
			final CSimulation game = TestObjects.allocate(CSimulation.class);
			TestObjects.set(game, "abilityData", data);
			final CLevelingAbility ability = (CLevelingAbility) data.getAbilityType(ID).createAbility(1);
			final String field = List.of("AEim", "Apxf", "Abli").contains(code) ? "areaOfEffect" : "castRange";
			AbilityNatives.applyLevel(game, null, ID, ability, 3);
			assertEquals(3, ability.getLevel(), code);
			assertEquals(30f, TestObjects.get(ability, field), code);
			AbilityNatives.applyLevel(game, null, ID, ability, 2);
			assertEquals(20f, TestObjects.get(ability, field), code);
		}
	}

	@Test
	void aPotionOfALevelSetByAScriptGivesWhatTheLevelGives() {
		for (final String code : new String[] { "AIhe", "AIma" }) {
			final CAbilityData data = new CAbilityData(AreaSpellGame.table("[A000]\ncode=" + code + "\nlevels=2\n"
					+ "targs1=ground\ntargs2=ground\nDataA1=100\nDataA2=250\nCool1=5\nCool2=9\n"), 1, List.of());
			final CSimulation game = TestObjects.allocate(CSimulation.class);
			TestObjects.set(game, "abilityData", data);
			final CLevelingAbility ability = (CLevelingAbility) data.getAbilityType(ID).createAbility(1);
			AbilityNatives.applyLevel(game, null, ID, ability, 2);
			assertEquals(250, TestObjects.get(ability, code.equals("AIhe") ? "lifeToRegain" : "manaToRegain"), code);
			assertEquals(9f, TestObjects.get(ability, "cooldown"), code);
		}
	}
}
