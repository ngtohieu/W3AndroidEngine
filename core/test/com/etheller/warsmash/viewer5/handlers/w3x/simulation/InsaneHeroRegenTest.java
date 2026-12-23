package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CPrimaryAttribute;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.ai.AIDifficulty;

/** The regeneration the heroes of a Computer (Insane) player get from Strength and Intelligence. */
class InsaneHeroRegenTest {
	private static final War3ID HERO = War3ID.fromString("Hpal");
	private static final int STRENGTH = 20;
	private static final int INTELLIGENCE = 10;
	private static final float LIFE_PER_STRENGTH = 0.05f;
	private static final float MANA_PER_INTELLIGENCE = 0.05f;

	private ProductionTestGame game;

	@BeforeEach
	@SuppressWarnings("unchecked")
	void setUp() {
		this.game = ProductionTestGame.create();
		TestObjects.set(this.game.getGameplayConstants(), "strRegenBonus", LIFE_PER_STRENGTH);
		TestObjects.set(this.game.getGameplayConstants(), "intRegenBonus", MANA_PER_INTELLIGENCE);
		final Map<War3ID, CUnitType> types = (Map<War3ID, CUnitType>) TestObjects.get(this.game, "types");
		final CUnitType type = types.get(ProductionTestGame.FOOTMAN);
		TestObjects.set(type, "typeId", HERO);
		TestObjects.set(type, "startingStrength", STRENGTH);
		TestObjects.set(type, "startingIntelligence", INTELLIGENCE);
		TestObjects.set(type, "primaryAttribute", CPrimaryAttribute.STRENGTH);
		TestObjects.set(type, "heroProperNames", List.of());
		types.put(HERO, type);
	}

	private CUnit hero() {
		final CUnit hero = this.game.addUnit(HERO);
		hero.setUnitSpecificAttacks(new ArrayList<>());
		hero.add(this.game, new CAbilityHero(500, List.of()));
		return hero;
	}

	private static void assertRegen(final int factor, final CUnit hero) {
		final CUnitStatsState stats = (CUnitStatsState) TestObjects.get(hero, "stats");
		assertEquals(STRENGTH * LIFE_PER_STRENGTH * factor, stats.lifeRegenStrengthBonus, 0.0001f);
		assertEquals(INTELLIGENCE * MANA_PER_INTELLIGENCE * factor, stats.manaRegenIntelligenceBonus, 0.0001f);
	}

	@Test
	void anInsaneComputersHeroRegeneratesTwiceAsMuchFromItsAttributes() {
		this.game.player().setAIDifficulty(AIDifficulty.INSANE);
		final CUnit hero = hero();
		assertRegen(2, hero);
		hero.getHeroData().calculateDerivatedFields(this.game, hero);
		assertRegen(2, hero);
	}

	@Test
	void theOtherLevelsAndPeopleGetTheUsualRegeneration() {
		for (final AIDifficulty difficulty : new AIDifficulty[] { null, AIDifficulty.NEWBIE, AIDifficulty.NORMAL }) {
			this.game.player().setAIDifficulty(difficulty);
			assertRegen(1, hero());
		}
	}

	@Test
	void aHeroGivenAwayRegeneratesAsItsNewOwnersHeroesDo() {
		this.game.player().setAIDifficulty(AIDifficulty.INSANE);
		final CUnit hero = hero();
		CUnitOwnership.changeOwner(hero, this.game, 1, false);
		assertRegen(1, hero);
		CUnitOwnership.changeOwner(hero, this.game, 0, false);
		assertRegen(2, hero);
	}
}
