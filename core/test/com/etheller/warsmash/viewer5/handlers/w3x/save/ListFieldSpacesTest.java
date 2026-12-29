package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitTypeRequirement;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemSpellBook;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbstractCAbilityTypeDefinition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUnitData;

/** A cell of the object data may hold spaces around the commas of a list ("Aspo, Aspt"): every entry counts. */
class ListFieldSpacesTest {
	private static final War3ID FIRST = War3ID.fromString("Aspo");
	private static final War3ID SECOND = War3ID.fromString("Aspt");
	private static final List<String> SPACED = Arrays.asList("Aspo", " Aspt ", " ");

	@Test
	void listsOfIds() {
		assertEquals(Arrays.asList(FIRST, SECOND), CUnitData.parseIDList(SPACED));
		assertEquals(Set.of(FIRST, SECOND), CUnitData.parseIDSet(SPACED));
	}

	@Test
	void requirementsWithTheirLevels() {
		final List<CUnitTypeRequirement> requirements = CUnitData.parseRequirements(SPACED, Arrays.asList("1", " 2"));
		assertEquals(2, requirements.size());
		assertEquals(SECOND, requirements.get(1).getRequirement());
		assertEquals(2, requirements.get(1).getRequiredLevel());
	}

	@Test
	void targetsAndClassifications() {
		assertEquals(EnumSet.of(CTargetType.AIR, CTargetType.GROUND), CTargetType.parseTargetTypeSet("air, ground"));
		assertNotNull(CUnitClassification.parseUnitClassification(" mechanical"));
	}

	@Test
	void theBuffsAndTheSpellsOfABook() {
		final Element ability = new Element("Atst", new DataTable(StringBundle.EMPTY));
		ability.setField("BuffID1", "Bspo", 0);
		ability.setField("BuffID1", " Bspt", 1);
		assertEquals(War3ID.fromString("Bspt"), AbstractCAbilityTypeDefinition.getBuffId(ability, 1, 1));
		ability.setField("DataA1", "Aspo", 0);
		ability.setField("DataA1", " Aspt", 1);
		final CAbilityItemSpellBook book = new CAbilityItemSpellBook(1, War3ID.fromString("Aspb"));
		book.populateData(ability, 1);
		assertEquals(Arrays.asList(FIRST, SECOND), TestObjects.get(book, "spellList"));
	}
}
