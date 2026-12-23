package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.StandardObjectData.WarcraftData;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.AreaSpellGame;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUpgradeData;

/** An upgrade whose data say that it applies to all units reaches also those whose type does not list it. */
class UpgradeForAllUnitsTest {
	private static final War3ID GLOBAL = War3ID.fromString("Rall");
	private static final War3ID LISTED = War3ID.fromString("Rone");
	private static final War3ID FOOTMAN = ProductionTestGame.FOOTMAN;
	private static final War3ID RIFLEMAN = ProductionTestGame.RIFLEMAN;

	private final ProductionTestGame game = ProductionTestGame.create();

	private void upgrades(final String global) {
		final WarcraftData data = new WarcraftData(null);
		data.add(AreaSpellGame.table("[Rall]\nmaxlevel=2\nglobal=" + global
				+ "\neffect1=rhpx\nbase1=50\nmod1=25\n[Rone]\nmaxlevel=1\neffect1=rhpx\nbase1=7\nmod1=0\n"
				+ "[no upgrade]\nglobal=1\n[Ra]\nglobal=1\n"),
				"UpgradeData", true);
		TestObjects.set(this.game, "upgradeData", new CUpgradeData(null, data, null, 1));
		TestObjects.set(this.game.getUnitData(), "upgradeData", this.game.getUpgradeData());
		for (final War3ID id : new War3ID[] { FOOTMAN, RIFLEMAN }) {
			TestObjects.set(this.game.getUnitData().getUnitType(id), "maxLife", 100);
		}
	}

	private void research(final int player, final War3ID upgrade, final int level) {
		this.game.getPlayer(player).setTechResearched(this.game, upgrade, level);
	}

	private CUnit trained(final War3ID type) {
		final CUnit unit = this.game.addUnit(type);
		this.game.getUnitData().applyPlayerUpgradesToUnit(this.game, unit.getPlayerIndex(), unit.getUnitType(), unit);
		return unit;
	}

	@Test
	void itReachesUnitsThereAreAndUnitsMadeLater() {
		upgrades("1");
		final CUnit before = this.game.addUnit(FOOTMAN);
		research(0, GLOBAL, 1);
		assertEquals(150, before.getMaximumLife());
		assertEquals(150, trained(RIFLEMAN).getMaximumLife());
		research(0, GLOBAL, 2);
		assertEquals(175, before.getMaximumLife());
		research(0, GLOBAL, 0);
		assertEquals(100, before.getMaximumLife());
		research(0, LISTED, 1);
		assertEquals(100, before.getMaximumLife());
	}

	@Test
	void aUnitThatAlsoListsItHasItOnce() {
		upgrades("1");
		TestObjects.set(this.game.getUnitData().getUnitType(FOOTMAN), "upgradesUsed", List.of(LISTED, GLOBAL));
		research(0, GLOBAL, 1);
		research(0, LISTED, 1);
		final CUnit unit = trained(FOOTMAN);
		assertEquals(157, unit.getMaximumLife());
		this.game.getUnitData().unapplyPlayerUpgradesToUnit(this.game, 0, unit.getUnitType(), unit);
		assertEquals(100, unit.getMaximumLife());
	}

	@Test
	void aUnitGivenToAnotherPlayerHasTheUpgradesOfItsOwner() {
		upgrades("1");
		research(0, GLOBAL, 1);
		final CUnit unit = trained(FOOTMAN);
		CUnitOwnership.changeOwner(unit, this.game, 1, true);
		assertEquals(100, unit.getMaximumLife());
		research(1, GLOBAL, 2);
		assertEquals(175, unit.getMaximumLife());
		CUnitOwnership.changeOwner(unit, this.game, 0, true);
		assertEquals(150, unit.getMaximumLife());
	}

	@Test
	void withoutTheFlagOnlyUnitsThatListItHaveIt() {
		for (final String none : new String[] { "0", "", "_", "-" }) {
			upgrades(none);
			research(0, GLOBAL, 0);
			research(0, GLOBAL, 1);
			assertEquals(100, trained(FOOTMAN).getMaximumLife(), none);
		}
	}
}
