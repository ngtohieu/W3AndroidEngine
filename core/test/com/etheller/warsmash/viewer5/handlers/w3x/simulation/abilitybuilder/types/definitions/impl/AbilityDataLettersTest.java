package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.types.definitions.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.template.DataFieldLetter;

/** Ability data has twenty letters a level, A to T. */
class AbilityDataLettersTest {
	private static Element ability() {
		final Element ability = new Element("A000", new DataTable(StringBundle.EMPTY));
		ability.setField("code", "A000");
		for (final DataFieldLetter letter : DataFieldLetter.VALUES) {
			ability.setField("Data" + letter.name() + "1", "v" + letter.name());
		}
		return ability;
	}

	private static void assertAllLetters(final List<String> data) {
		for (final DataFieldLetter letter : DataFieldLetter.VALUES) {
			assertEquals("v" + letter.name(), data.get(letter.getIndex()), letter.name());
		}
	}

	@Test
	void theLettersRunFromAToT() {
		assertEquals(20, DataFieldLetter.VALUES.length);
		assertEquals(DataFieldLetter.T, DataFieldLetter.VALUES[19]);
		assertEquals(19, DataFieldLetter.T.getIndex());
		assertEquals(9, DataFieldLetter.J.getHandleId());
	}

	@Test
	void bothBuildersReadEveryLetter() {
		assertAllLetters(new CAbilityTypeDefinitionAbilityBuilder(null).createLevelData(ability(), 1).getData());
		assertAllLetters(new CAbilityTypeDefinitionAbilityTemplateBuilder(null).createLevelData(ability(), 1).getData());
	}
}
