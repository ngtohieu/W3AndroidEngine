package com.etheller.warsmash.viewer5.handlers.w3x.simulation.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CGameplayConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitTypeRequirement;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityPassiveSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilitySpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.types.definitions.impl.CAbilityTypeDefinitionAbilityBuilder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.types.definitions.impl.CAbilityTypeDefinitionAbilityTemplateBuilder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.types.impl.CAbilityTypeAbilityBuilderLevelData;

/** Whose requirements an ability has, with DepCheckAlias at 0, at 1 and missing from the data. */
class AbilityRequirementDataTest {
	private static final String[] MISC = { "DepCheckAlias=1\n", "", "DepCheckAlias=0\n" };
	private static final String BASE_NEEDS = "hbar 1";
	private static final String OWN_NEEDS = "hkee 2";
	private static final String[] EXPECTED = { OWN_NEEDS, OWN_NEEDS, BASE_NEEDS };

	private static DataTable text(final String text) {
		final DataTable table = new DataTable(StringBundle.EMPTY);
		try {
			table.readTXT(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)), true);
		}
		catch (final IOException e) {
			throw new IllegalStateException(e);
		}
		return table;
	}

	private static DataTable abilities(final String code) {
		return text("[" + code + "]\ncode=" + code + "\nlevels=1\ncheckDep=1\nCool1=5\ntargs1=ground\nDataA1=6\nRequires=hbar\n"
				+ "Requiresamount=1\n[A000]\ncode=" + code
				+ "\nlevels=1\ncheckDep=1\nCool1=9\ntargs1=ground\nDataA1=6\nRequires=hkee\nRequiresamount=2\n");
	}

	private static CAbilityData abilityData(final DataTable abilities, final String misc) {
		return new CAbilityData(AbilityRequirementData.of(abilities, new CGameplayConstants(text("[Misc]\n" + misc))), 1,
				Collections.emptyList());
	}

	@SuppressWarnings("unchecked")
	private static String needs(final Object holder) {
		return needs((List<CUnitTypeRequirement>) TestObjects.get(holder, "requirements"));
	}

	private static String needs(final List<CUnitTypeRequirement> requirements) {
		final List<String> texts = new ArrayList<>();
		for (final CUnitTypeRequirement requirement : requirements) {
			texts.add(requirement.getRequirement().asStringValue() + " " + requirement.getRequiredLevel());
		}
		return String.join(",", texts);
	}

	private static <T extends CAbility> void assertNeeds(final String code, final Class<T> kind) {
		for (int i = 0; i < MISC.length; i++) {
			final CAbilityData data = abilityData(abilities(code), MISC[i]);
			assertEquals(EXPECTED[i], needs(kind.cast(data.createAbility(War3ID.fromString("A000"), 1))), MISC[i]);
			assertEquals(BASE_NEEDS, needs(kind.cast(data.createAbility(War3ID.fromString(code), 2))), MISC[i]);
		}
	}

	@Test
	void aSpell() {
		assertNeeds("Aweb", CAbilitySpellBase.class);
	}

	@Test
	void aPassive() {
		assertNeeds("Ault", CAbilityPassiveSpellBase.class);
	}

	@Test
	void anInventory() {
		assertNeeds("AInv", CAbilityInventory.class);
	}

	@Test
	void anAbilityOfTheAbilityBuilder() {
		for (int i = 0; i < MISC.length; i++) {
			final GameObject own = abilityData(abilities("AHad"), MISC[i]).getEditorData("A000");
			for (final Object definition : new Object[] { new CAbilityTypeDefinitionAbilityBuilder(null),
					new CAbilityTypeDefinitionAbilityTemplateBuilder(null) }) {
				final CAbilityTypeAbilityBuilderLevelData level = (CAbilityTypeAbilityBuilderLevelData) TestObjects.call(
						definition, "createLevelData", new Class<?>[] { GameObject.class, int.class }, own, 1);
				assertEquals(EXPECTED[i], needs(level.getRequirements()), MISC[i]);
				assertEquals(9f, level.getCooldown(), 0f, "every other field stays the ability's own");
			}
		}
	}

	@Test
	void theDataIsLeftAloneUnlessTheMapAsksForIt() {
		final DataTable abilities = abilities("AHad");
		for (int i = 0; i < 2; i++) {
			final CGameplayConstants constants = new CGameplayConstants(text("[Misc]\n" + MISC[i]));
			assertSame(abilities, AbilityRequirementData.of(abilities, constants));
		}
	}

	@Test
	void anAbilityIsAlwaysTheSameObjectAsSavedGamesNameItByItsId() {
		final CAbilityData data = abilityData(abilities("AHad"), "DepCheckAlias=0\n");
		assertSame(data.getEditorData("A000"), data.getEditorData("A000"));
		assertEquals("A000", data.getEditorData("A000").getId());
	}

	@Test
	void anAbilityWhoseBaseIsNotInTheDataKeepsItsOwnRequirements() {
		final CAbilityData data = abilityData(text("[A000]\ncode=AHad\nRequires=hkee\n"), "DepCheckAlias=0\n");
		assertEquals("hkee", data.getEditorData("A000").getField("Requires"));
	}
}
