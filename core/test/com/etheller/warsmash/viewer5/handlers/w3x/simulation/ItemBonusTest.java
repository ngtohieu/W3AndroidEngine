package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.SecondaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemAttackBonus;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemLifeBonus;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemManaBonus;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.AreaSpellGame;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.human.mountainking.CBuffAvatar;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.forsakenpaladin.CBuffCleansingFire;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.tinker.CAbilityEngineeringUpgrade;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffTimed;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.impl.CAbilityTypeEngineeringUpgrade;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.impl.CAbilityTypeEngineeringUpgradeLevelData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CWeaponType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackNormal;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuffType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.NoRenderController;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;

/** The bonuses carried items give: they come with the item and go with it, and leave nothing behind. */
class ItemBonusTest {
	private static final War3ID ID = War3ID.fromString("AItt");

	private final ProductionTestGame game = ProductionTestGame.create();
	private final CUnit unit = this.game.addUnit(ProductionTestGame.FOOTMAN);

	ItemBonusTest() {
		TestObjects.set(this.game, "simulationRenderController", new NoRenderController(
				(SimulationRenderController) TestObjects.get(this.game, "simulationRenderController")));
		this.unit.setUnitSpecificAttacks(new ArrayList<>());
	}

	private static GameObject manaData(final int bonus, final int secondLevel) {
		return AreaSpellGame.table("[AItt]\nAnimnames=spell\ntargs1=ground\ntargs2=ground\nDataA1=" + bonus
				+ "\nDataA2=" + secondLevel + "\n").get("AItt");
	}

	private CAbilityItemManaBonus manaItem(final int bonus) {
		final CAbilityItemManaBonus item = new CAbilityItemManaBonus(20, ID);
		item.populate(manaData(bonus, 2 * bonus), 1);
		return item;
	}

	private void setMana(final int maximum, final float mana) {
		this.unit.setMaximumMana(maximum);
		this.unit.setMana(mana);
	}

	private void assertMana(final int maximum, final float mana) {
		assertEquals(maximum, this.unit.getMaximumMana());
		assertEquals(mana, this.unit.getMana(), 0.01f);
	}

	private void assertLife(final int maximum, final float life) {
		assertEquals(maximum, this.unit.getMaximumLife());
		assertEquals(life, this.unit.getLife(), 0.01f);
	}

	private void addBuff(final NonStackingStatBuffType type, final float value) {
		this.unit.addNonStackingStatBuff(this.game, new NonStackingStatBuff(type, "test", value));
	}

	@Test
	void aLifeItemPutDownLeavesTheLifeOfAHandicappedPlayerAsItWas() {
		this.unit.setHandicap(0.5f);
		assertLife(50, 50);
		final CAbilityItemLifeBonus item = new CAbilityItemLifeBonus(20, ID, ID, 60);
		for (int i = 0; i < 2; i++) {
			this.unit.add(this.game, item);
			assertLife(80, 80);
			this.unit.remove(this.game, item);
			assertLife(50, 50);
		}
	}

	@Test
	void aLifeItemPutDownUnderALifeBuffTakesOnlyItsOwn() {
		addBuff(NonStackingStatBuffType.MAXHP, 40);
		final CAbilityItemLifeBonus item = new CAbilityItemLifeBonus(20, ID, ID, 60);
		this.unit.add(this.game, item);
		this.unit.remove(this.game, item);
		assertEquals(100, this.unit.getBaseMaximumLife());
		assertEquals(140, this.unit.getMaximumLife());
	}

	@Test
	void aManaItemUnderAManaBuffAddsAndTakesOnlyItsOwn() {
		setMana(200, 100);
		addBuff(NonStackingStatBuffType.MAXMP, 50);
		final CAbilityItemManaBonus item = manaItem(100);
		this.unit.add(this.game, item);
		assertEquals(350, this.unit.getMaximumMana());
		this.unit.remove(this.game, item);
		assertEquals(250, this.unit.getMaximumMana());
		assertEquals(200, this.unit.getBaseMaximumMana());
	}

	@Test
	void aUnitWithoutManaCarriesAManaItemWithoutHarm() {
		final CAbilityItemManaBonus item = manaItem(100);
		this.unit.add(this.game, item);
		assertMana(100, 0);
		this.unit.setMana(30);
		this.unit.remove(this.game, item);
		assertMana(0, 0);
	}

	@Test
	void twoManaItemsAddUpAndTheManaKeepsItsShare() {
		setMana(200, 100);
		final CAbilityItemManaBonus first = manaItem(100);
		final CAbilityItemManaBonus second = manaItem(100);
		this.unit.add(this.game, first);
		this.unit.add(this.game, second);
		assertMana(400, 200);
		this.unit.remove(this.game, first);
		this.unit.remove(this.game, second);
		assertMana(200, 100);
	}

	@Test
	void aManaItemOfAnotherLevelGivesAndTakesTheNewBonus() {
		setMana(200, 100);
		final CAbilityItemManaBonus item = manaItem(100);
		this.unit.add(this.game, item);
		item.populate(manaData(100, 200), 2);
		assertMana(400, 200);
		this.unit.remove(this.game, item);
		assertMana(200, 100);
	}

	@Test
	void aStunAndASilenceLeaveTheManaOfAnItem() {
		setMana(200, 100);
		this.unit.add(this.game, manaItem(100));
		for (final StateModBuffType type : new StateModBuffType[] { StateModBuffType.DISABLE_ALL,
				StateModBuffType.DISABLE_SPELLS }) {
			final StateModBuff buff = new StateModBuff(type, 1);
			this.unit.addStateModBuff(buff);
			this.unit.computeUnitState(this.game, type);
			assertMana(300, 150);
			this.unit.removeStateModBuff(buff);
			this.unit.computeUnitState(this.game, type);
			assertMana(300, 150);
		}
	}

	private static CUnitAttack attack() {
		return attack(10);
	}

	private void assertDamageBonus(final int bonus) {
		assertEquals(bonus, this.unit.getUnitSpecificAttacks().get(0).getTemporaryDamageBonus());
	}

	@Test
	void theDamageOfAnItemStaysThroughAChangeOfTypeAndGoesWithTheItem() {
		for (final War3ID type : new War3ID[] { ProductionTestGame.FOOTMAN, ProductionTestGame.RIFLEMAN }) {
			TestObjects.set(this.game.getUnitData().getUnitType(type), "attacks", new ArrayList<>(List.of(attack())));
		}
		this.unit.setUnitSpecificAttacks(new ArrayList<>(List.of(attack())));
		final CAbilityItemAttackBonus item = new CAbilityItemAttackBonus(20, ID, ID, 9);
		item.setPermanent(true);
		this.unit.add(this.game, item);
		assertDamageBonus(9);
		this.unit.setTypeId(this.game, ProductionTestGame.RIFLEMAN, true);
		assertDamageBonus(9);
		this.unit.setTypeId(this.game, ProductionTestGame.FOOTMAN, true);
		assertDamageBonus(9);
		this.unit.remove(this.game, item);
		assertDamageBonus(0);
	}

	@Test
	void theDamageOfAvatarAndCleansingFireStaysThroughAChangeOfTypeAndGoesWithTheBuff() {
		for (final War3ID type : new War3ID[] { ProductionTestGame.FOOTMAN, ProductionTestGame.RIFLEMAN }) {
			TestObjects.set(this.game.getUnitData().getUnitType(type), "attacks", new ArrayList<>(List.of(attack())));
		}
		for (final CBuffTimed buff : new CBuffTimed[] { new CBuffAvatar(21, ID, 60, 500, 20, 5),
				new CBuffCleansingFire(22, ID, 60, 2f) }) {
			this.unit.setUnitSpecificAttacks(new ArrayList<>(List.of(attack())));
			this.unit.add(this.game, buff);
			assertDamageBonus(20);
			this.unit.setTypeId(this.game, ProductionTestGame.RIFLEMAN, true);
			assertDamageBonus(20);
			this.unit.setTypeId(this.game, ProductionTestGame.FOOTMAN, true);
			assertDamageBonus(20);
			this.unit.remove(this.game, buff);
			assertDamageBonus(0);
			assertEquals(100, this.unit.getMaximumLife());
		}
	}

	private static CUnitAttack attack(final int damageBase) {
		return new CUnitAttackNormal(0.5f, 0.5f, CAttackType.NORMAL, 1.35f, damageBase, 2, 6, 1, 90, 250f, true,
				EnumSet.of(CTargetType.GROUND), "sound", CWeaponType.NORMAL, EnumSet.noneOf(SecondaryTag.class));
	}

	private List<Integer> damageBonuses() {
		final List<Integer> bonuses = new ArrayList<>();
		for (final CUnitAttack attack : this.unit.getUnitSpecificAttacks()) {
			bonuses.add(attack.getTemporaryDamageBonus());
		}
		return bonuses;
	}

	@Test
	void cleansingFireGivesAndTakesEachAttackItsOwnShare() {
		TestObjects.set(this.game.getUnitData().getUnitType(ProductionTestGame.RIFLEMAN), "attacks",
				new ArrayList<>(List.of(attack(20), attack(30), attack(5))));
		TestObjects.set(this.game.getUnitData().getUnitType(ProductionTestGame.FOOTMAN), "attacks",
				new ArrayList<>(List.of(attack(10))));
		this.unit.setUnitSpecificAttacks(new ArrayList<>(List.of(attack(10), attack(40))));
		final CBuffTimed buff = new CBuffCleansingFire(22, ID, 60, 0.5f);
		this.unit.add(this.game, buff);
		assertEquals(List.of(5, 20), damageBonuses());
		this.unit.remove(this.game, buff);
		assertEquals(List.of(0, 0), damageBonuses());

		this.unit.add(this.game, buff);
		this.unit.setTypeId(this.game, ProductionTestGame.RIFLEMAN, true);
		assertEquals(List.of(10, 15, 3), damageBonuses());
		this.unit.setTypeId(this.game, ProductionTestGame.FOOTMAN, true);
		assertEquals(List.of(5), damageBonuses());
		this.unit.remove(this.game, buff);
		assertEquals(List.of(0), damageBonuses());
	}

	@Test
	void aCleansingFireOfAnOlderSaveTakesWhatItGave() {
		this.unit.setUnitSpecificAttacks(new ArrayList<>(List.of(attack(10))));
		final CBuffTimed buff = new CBuffCleansingFire(22, ID, 60, 0.5f);
		this.unit.add(this.game, buff);
		TestObjects.set(buff, "appliedToAttacks", null);
		TestObjects.set(buff, "applied", 5);
		this.unit.remove(this.game, buff);
		assertEquals(List.of(0), damageBonuses());
	}

	@Test
	void theDamageOfAnEngineeringUpgradeStaysThroughAChangeOfTypeAndGoesWithIt() {
		for (final War3ID type : new War3ID[] { ProductionTestGame.FOOTMAN, ProductionTestGame.RIFLEMAN }) {
			TestObjects.set(this.game.getUnitData().getUnitType(type), "attacks", new ArrayList<>(List.of(attack())));
		}
		this.unit.setUnitSpecificAttacks(new ArrayList<>(List.of(attack())));
		final CAbilityTypeEngineeringUpgrade type = new CAbilityTypeEngineeringUpgrade(ID, ID,
				List.of(new CAbilityTypeEngineeringUpgradeLevelData(EnumSet.noneOf(CTargetType.class), 0.1f, 4, null,
						List.of()),
						new CAbilityTypeEngineeringUpgradeLevelData(EnumSet.noneOf(CTargetType.class), 0.2f, 8, null,
								List.of())));
		final CAbilityEngineeringUpgrade upgrade = new CAbilityEngineeringUpgrade(20, ID, ID, type);
		upgrade.setPermanent(true);
		this.unit.add(this.game, upgrade);
		assertDamageBonus(4);
		this.unit.setTypeId(this.game, ProductionTestGame.RIFLEMAN, true);
		assertDamageBonus(4);
		upgrade.setLevel(this.game, this.unit, 2);
		assertDamageBonus(8);
		this.unit.setTypeId(this.game, ProductionTestGame.FOOTMAN, true);
		assertDamageBonus(8);
		this.unit.remove(this.game, upgrade);
		assertDamageBonus(0);
	}
}
