package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.nightelf.root.CAbilityRoot;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.queue.CAbilityRally;

/** An ability of a map under an id of its own, on a unit, a hero or an item that the base ability is not made for. */
class CopiedAbilitiesTest {
	private static final String COPY = "Q000";

	private static ContinuedGame game(final String id) throws IOException {
		final ContinuedGame game = new ContinuedGame(new ScriptedAbilities(id).copy(COPY));
		game.playTo(2);
		return game;
	}

	private static List<CAbility> found(final CUnit unit, final Class<?> type) {
		final List<CAbility> found = new ArrayList<>();
		for (final CAbility ability : unit.getAbilities()) {
			if (type.isInstance(ability)) {
				found.add(ability);
			}
		}
		return found;
	}

	@Test
	void aCopiedRallyAbilityKeepsItsIdAndCanBeTakenAway() throws IOException {
		final ContinuedGame game = game("ARal");
		try {
			final CUnit unit = game.place(ScriptedAbilities.CARRIER, 0, 1000, 1000);
			ScriptedAbilities.call(game, "Learn", unit, COPY, null, 0);
			assertEquals(1, found(unit, CAbilityRally.class).size());
			assertEquals(War3ID.fromString(COPY), found(unit, CAbilityRally.class).get(0).getAlias());
			ScriptedAbilities.call(game, "Forget", unit, COPY, null, 0);
			assertTrue(found(unit, CAbilityRally.class).isEmpty());
		}
		finally {
			game.close();
		}
	}

	@Test
	void aUnitWithARallyPointTakesNoSecondOne() throws IOException {
		final ContinuedGame game = game("Asac");
		try {
			final CUnit unit = game.place(ScriptedAbilities.CARRIER, 0, 1000, 1000);
			ScriptedAbilities.call(game, "Learn", unit, "Asac", null, 0);
			assertEquals(1, found(unit, CAbilityRally.class).size());
			ScriptedAbilities.call(game, "Learn", unit, COPY, null, 0);
			assertEquals(1, found(unit, CAbilityRally.class).size());
		}
		finally {
			game.close();
		}
	}

	@Test
	void aHeroWithoutAGroundOfItsOwnTakesRootAndStaysAHero() throws IOException {
		final ContinuedGame game = game("Aroo");
		try {
			final CUnit hero = game.place(ScriptedAbilities.HERO_CARRIER, 0, 1000, 1000);
			ScriptedAbilities.call(game, "Learn", hero, COPY, null, 0);
			game.playTo(4);
			final CAbility heroic = found(hero, CAbilityHero.class).get(0);
			final CAbilityRoot root = (CAbilityRoot) found(hero, CAbilityRoot.class).get(0);
			root.setRooted(false, hero, game.game);
			assertSame(heroic, found(hero, CAbilityHero.class).get(0));
			game.playTo(8);
			root.setRooted(true, hero, game.game);
			assertSame(heroic, found(hero, CAbilityHero.class).get(0));
			game.playTo(12);
		}
		finally {
			game.close();
		}
	}

	@Test
	void anItemWhoseAbilityAScriptTookAwayTakesNothingMoreWhenItGoes() throws IOException {
		final ContinuedGame game = game("AIde");
		try {
			final CUnit hero = game.place(ScriptedAbilities.HERO_CARRIER, 0, 1000, 1000);
			game.playTo(4);
			final float before = hero.getCurrentDefenseDisplay();
			final float bonus = hero.getTemporaryDefenseBonus();
			final CItem item = game.game.createItem(War3ID.fromString(ScriptedAbilities.ITEM), 1000, 1000);
			hero.getInventoryData().giveItem(game.game, hero, item, false);
			assertFalse(bonus == hero.getTemporaryDefenseBonus(), "the item does nothing");
			ScriptedAbilities.call(game, "Forget", hero, COPY, null, 0);
			assertEquals(bonus, hero.getTemporaryDefenseBonus());
			game.game.removeItem(item);
			assertEquals(bonus, hero.getTemporaryDefenseBonus());
			assertEquals(before, hero.getCurrentDefenseDisplay());
		}
		finally {
			game.close();
		}
	}

	@Test
	void aFormWhoseUnitTypeAScriptMadeUnknownCostsNothing() throws IOException {
		for (int i = 6; i < 75; i++) {
			final int changed = i;
			final ContinuedGame game = ScriptedAbilities.withFields(new ContinuedGame(new ScriptedAbilities("Abrf") {
				private CUnit unit;

				@Override
				void before(final int step, final ContinuedGame played) {
					super.before(step, played);
					if (step == 1) {
						this.unit = played.place(CARRIER, 0, 1000, 1000);
					}
					else if (step == 3) {
						call(played, "Learn", this.unit, COPY, null, 0);
					}
					else if ((step == 5) || (step == 75)) {
						use(played, this.unit, COPY, 1000, 1000);
					}
					else if (step == changed) {
						set(played, this.unit, COPY, -100);
					}
				}
			}.copy(COPY)));
			try {
				game.playTo(120);
			}
			finally {
				game.close();
			}
		}
	}
}
