package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;

/** A script that asks a hero for a skill of another hero teaches nothing and costs nothing. */
class HeroSkillSelectTest extends HeroTestWorld {
	@Test
	void onlyTheHerosOwnSkillsAreLearned() {
		final CUnit unit = at(unit(PALADIN, OWNER, X, Y).getHandleId());
		final CAbilityHero hero = new CAbilityHero(this.game.getHandleIdAllocator().createHandleId(),
				List.of(ULTIMATE));
		unit.remove(this.game, unit.getHeroData());
		unit.add(this.game, hero);
		assertEquals(1, hero.getSkillPoints());

		hero.selectHeroSkill(this.game, unit, SKILL);

		assertEquals(0, unit.getAbilityLevel(SKILL));
		assertEquals(1, hero.getSkillPoints());

		hero.setSkillPoints(0);
		hero.selectHeroSkill(this.game, unit, SKILL);

		assertEquals(0, unit.getAbilityLevel(SKILL));
		assertEquals(0, hero.getSkillPoints());
	}
}
