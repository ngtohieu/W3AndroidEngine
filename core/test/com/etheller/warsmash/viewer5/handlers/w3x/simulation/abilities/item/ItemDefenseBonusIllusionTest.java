package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.EnumSet;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CGameplayConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;

/** The armor an item gives, and whether an illusion's copy of the item gives it too. */
class ItemDefenseBonusIllusionTest {
	private static CSimulation simulation(final String misc) throws IOException {
		final DataTable table = new DataTable(StringBundle.EMPTY);
		table.readTXT(new ByteArrayInputStream(("[Misc]\n" + misc).getBytes(StandardCharsets.UTF_8)), true);
		final CSimulation simulation = TestObjects.allocate(CSimulation.class);
		TestObjects.set(simulation, "gameplayConstants", new CGameplayConstants(table));
		return simulation;
	}

	private static CUnit unit(final boolean illusion) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(type, "targetedAs", EnumSet.noneOf(CTargetType.class));
		TestObjects.set(type, "defenseType", CDefenseType.NORMAL);
		final CUnit unit = new CUnit(1, 0, 0f, 0f, 100f, War3ID.fromString("hfoo"), 0f, 0f, 100, 0f, 0, 270, 522, 0,
				type);
		TestObjects.set(TestObjects.get(unit, "illusionState"), "illusion", illusion);
		return unit;
	}

	private static CAbilityItemDefenseBonus item() {
		return new CAbilityItemDefenseBonus(2, War3ID.fromString("AIde"), War3ID.fromString("AId3"), 3);
	}

	/** The armor bonus with the item, after the item's bonus became 5, and without the item. */
	private static void assertArmor(final CSimulation simulation, final CUnit unit, final float with,
			final float changed) {
		unit.setTemporaryDefenseBonus(1f);
		final CAbilityItemDefenseBonus item = item();
		item.onAdd(simulation, unit);
		assertEquals(1f + with, unit.getTotalTemporaryDefenseBonus(), 0f);
		item.setDefenseBonus(simulation, unit, 5);
		assertEquals(1f + changed, unit.getTotalTemporaryDefenseBonus(), 0f);
		item.onRemove(simulation, unit);
		assertEquals(1f, unit.getTotalTemporaryDefenseBonus(), 0f);
	}

	@Test
	void anIllusionGetsNoArmorWhenTheConstantsSaySo() throws IOException {
		assertArmor(simulation("IllusionsGetDefenseBonus=0\n"), unit(true), 0f, 0f);
	}

	@Test
	void anIllusionGetsTheArmorWhenTheConstantsAllowItOrSayNothing() throws IOException {
		assertArmor(simulation("IllusionsGetDefenseBonus=1\n"), unit(true), 3f, 5f);
		assertArmor(simulation(""), unit(true), 3f, 5f);
	}

	@Test
	void aRealUnitAlwaysGetsTheArmor() throws IOException {
		assertArmor(simulation("IllusionsGetDefenseBonus=0\n"), unit(false), 3f, 5f);
		assertArmor(simulation("IllusionsGetDefenseBonus=1\n"), unit(false), 3f, 5f);
	}
}
