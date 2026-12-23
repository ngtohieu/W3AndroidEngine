package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.function.Consumer;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.SecondaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CPrimaryAttribute;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemStatBonus;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.AreaSpellGame;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CWeaponType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackNormal;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CAbilityData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUnitData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuffType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.upgrade.CUpgradeEffect;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.upgrade.CUpgradeEffectAttackDamage;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.upgrade.CUpgradeEffectHitPoints;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.upgrade.CUpgradeEffectManaPoints;

/** What the attributes of a hero give: all of it goes again with the points it came from. */
class HeroAttributeTest {
	private static final War3ID ID = War3ID.fromString("AIsx");

	private final ProductionTestGame game = ProductionTestGame.create();
	private final CUnitType type = this.game.getUnitData().getUnitType(ProductionTestGame.FOOTMAN);

	HeroAttributeTest() {
		constants(25, 15);
		final CGameplayConstants constants = this.game.getGameplayConstants();
		TestObjects.set(constants, "strAttackBonus", 1f);
		TestObjects.set(constants, "agiDefenseBonus", 0.3f);
		TestObjects.set(constants, "agiDefenseBase", -2f);
		TestObjects.set(constants, "agiAttackSpeedBonus", 0.02f);
		TestObjects.set(constants, "strRegenBonus", 0.05f);
		TestObjects.set(constants, "intRegenBonus", 0.05f);
		TestObjects.set(this.type, "startingStrength", 22);
		TestObjects.set(this.type, "startingAgility", 13);
		TestObjects.set(this.type, "startingIntelligence", 17);
		TestObjects.set(this.type, "strengthPerLevel", 2.7f);
		TestObjects.set(this.type, "agilityPerLevel", 1.5f);
		TestObjects.set(this.type, "intelligencePerLevel", 1.8f);
		TestObjects.set(this.type, "primaryAttribute", CPrimaryAttribute.STRENGTH);
		TestObjects.set(this.type, "heroProperNames", List.of());
		for (final String list : new String[] { "structuresBuilt", "unitsTrained", "researchesAvailable", "upgradesTo",
				"itemsSold", "itemsMade", "unitsSold", "heroAbilityList" }) {
			TestObjects.set(this.type, list, Collections.emptyList());
		}
		TestObjects.set(this.type, "attacks", new ArrayList<>(List.of(attack())));
	}

	private void constants(final float life, final float mana) {
		TestObjects.set(this.game.getGameplayConstants(), "strHitPointBonus", life);
		TestObjects.set(this.game.getGameplayConstants(), "intManaBonus", mana);
	}

	private static CUnitAttack attack() {
		return new CUnitAttackNormal(0.5f, 0.5f, CAttackType.HERO, 2.2f, 0, 2, 6, 1, 100, 250f, true,
				EnumSet.of(CTargetType.GROUND), "sound", CWeaponType.NORMAL, EnumSet.noneOf(SecondaryTag.class));
	}

	private CUnit hero(final int maximumMana) {
		final CUnit hero = this.game.addUnit(ProductionTestGame.FOOTMAN);
		hero.setUnitSpecificAttacks(new ArrayList<>(List.of(attack())));
		hero.setMaximumMana(maximumMana);
		hero.setMana(maximumMana);
		hero.add(this.game, new CAbilityHero(500, List.of()));
		return hero;
	}

	private static String numbers(final CUnit hero) {
		final CUnitAttack attack = hero.getUnitSpecificAttacks().get(0);
		return "life " + hero.getMaximumLife() + " mana " + hero.getMaximumMana() + " share "
				+ Math.round((1000 * hero.getLife()) / hero.getMaximumLife()) + " "
				+ Math.round((1000 * hero.getMana()) / hero.getMaximumMana()) + " armor "
				+ hero.getCurrentDefenseDisplay() + " " + TestObjects.get(TestObjects.get(hero, "defenseState"),
						"currentDefense")
				+ " damage " + attack.getTotalBaseDamage() + "+" + attack.getTotalTemporaryDamageBonus() + " speed "
				+ attack.getTotalAttackSpeedPercent() + " regen "
				+ TestObjects.get(TestObjects.get(hero, "stats"), "lifeRegenStrengthBonus") + " "
				+ TestObjects.get(TestObjects.get(hero, "stats"), "manaRegenIntelligenceBonus");
	}

	private void assertThereAndBack(final Consumer<CUnit> there, final Consumer<CUnit> back) {
		for (final float[] bonuses : new float[][] { { 25, 15 }, { 12.5f, 7.5f }, { 0.3f, 0.7f } }) {
			constants(bonuses[0], bonuses[1]);
			final CUnit hero = hero(100);
			final String before = numbers(hero);
			there.accept(hero);
			assertNotEquals(before, numbers(hero));
			back.accept(hero);
			assertEquals(before, numbers(hero));
		}
	}

	@Test
	void anItemAddsAndTakesTheSame() {
		for (int points = 1; points < 6; points++) {
			final CAbilityItemStatBonus item = new CAbilityItemStatBonus(20, ID, ID, points, points, points);
			assertThereAndBack(hero -> hero.add(this.game, item), hero -> hero.remove(this.game, item));
		}
	}

	@Test
	void manySmallGainsTakenBackAtOnceLeaveNothing() {
		assertThereAndBack(hero -> {
			for (int i = 0; i < 5; i++) {
				hero.getHeroData().addStrengthBase(this.game, hero, 1);
				hero.getHeroData().addAgilityBase(this.game, hero, 1);
				hero.getHeroData().addIntelligenceBase(this.game, hero, 1);
			}
		}, hero -> {
			hero.getHeroData().addStrengthBase(this.game, hero, -5);
			hero.getHeroData().addAgilityBase(this.game, hero, -5);
			hero.getHeroData().addIntelligenceBase(this.game, hero, -5);
		});
	}

	@Test
	void theAttributesTakeOnlyTheirOwnFromUnderAScriptAndABuff() {
		final NonStackingStatBuff life = new NonStackingStatBuff(NonStackingStatBuffType.MAXHP, "test", 40);
		final NonStackingStatBuff strength = new NonStackingStatBuff(NonStackingStatBuffType.STR, "test", 4);
		assertThereAndBack(hero -> {
			hero.addNonStackingStatBuff(this.game, strength);
			hero.addNonStackingStatBuff(this.game, life);
			hero.getHeroData().addStrengthBonus(this.game, hero, 3);
		}, hero -> {
			hero.removeNonStackingStatBuff(this.game, strength);
			hero.getHeroData().addStrengthBonus(this.game, hero, -3);
			hero.removeNonStackingStatBuff(this.game, life);
		});
	}

	private void setLevel(final CUnit hero, final int level) {
		TestObjects.set(hero.getHeroData(), "heroLevel", level);
		hero.getHeroData().calculateDerivatedFields(this.game, hero);
	}

	@Test
	void levelsGainedOneByOneAndStrippedAtOnceLeaveNothing() {
		assertThereAndBack(hero -> {
			for (int level = 2; level <= 10; level++) {
				setLevel(hero, level);
			}
		}, hero -> setLevel(hero, 1));
	}

	/** Values a script sets stay the script's own, whatever items and upgrades come and go on top of them. */
	@Test
	void theValuesAScriptSetComeBackWhenItemsAndUpgradesAreGone() {
		final CAbilityItemStatBonus item = new CAbilityItemStatBonus(20, ID, ID, 3, 3, 3);
		final CUpgradeEffect[] upgrades = { new CUpgradeEffectHitPoints(60, 0), new CUpgradeEffectManaPoints(60, 0),
				new CUpgradeEffectAttackDamage(4, 0) };
		final CUnit hero = hero(100);
		hero.setMaximumLife(777);
		hero.setMaximumMana(333);
		hero.setTotalDefense(12.5f);
		hero.getUnitSpecificAttacks().get(0).setDamageBase(31);
		final String before = numbers(hero);
		hero.add(this.game, item);
		for (final CUpgradeEffect upgrade : upgrades) {
			upgrade.apply(this.game, hero, 1);
		}
		assertNotEquals(before, numbers(hero));
		hero.remove(this.game, item);
		for (final CUpgradeEffect upgrade : upgrades) {
			upgrade.unapply(this.game, hero, 1);
		}
		assertEquals(before, numbers(hero));
	}

	@Test
	void aHeroWithoutManaGetsAnEmptyPoolFromItsIntelligence() {
		final CUnit hero = hero(0);
		assertEquals(17 * 15, hero.getMaximumMana());
		assertEquals(0f, hero.getMana());
	}

	@Test
	void aUnitTurnedIntoAHeroGetsItsAttributesOnce() {
		TestObjects.set(this.type, "hero", true);
		final CAbilityData abilityData = TestObjects.allocate(CAbilityData.class);
		TestObjects.set(abilityData, "aliasToAbilityType", new HashMap<>());
		TestObjects.set(abilityData, "abilityData", AreaSpellGame.table("[Axxx]\ncode=Axxx\n"));
		TestObjects.set(this.game, "abilityData", abilityData);
		final CUnit unit = this.game.addUnit(ProductionTestGame.FOOTMAN);
		unit.setMaximumMana(100);
		new CUnitData(null, null, null, null, null, 0, 1).addMissingDefaultAbilitiesToUnit(this.game,
				this.game.getHandleIdAllocator(), this.type, false, 100, 0, unit);
		assertEquals(100 + (22 * 25), unit.getMaximumLife());
		assertEquals(100 + (17 * 15), unit.getMaximumMana());
	}
}
