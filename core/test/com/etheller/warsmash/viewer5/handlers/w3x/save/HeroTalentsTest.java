package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityTalents;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderExecutor;

/** The talents of a hero: bought in order, one of a tier, and kept wherever the hero goes. */
class HeroTalentsTest extends HeroSystemsWorld {
	private int bare;

	@BeforeEach
	void begin() throws IOException {
		start(new Story());
		this.bare = agility();
	}

	private CAbilityTalents talents() {
		return CAbilityTalents.of(this.hero);
	}

	private void points(final int points) {
		both(played -> CAbilityTalents.of(played.unit(HERO, 0, 0)).addPoints(played.unit(HERO, 0, 0), points));
	}

	private void choose(final int tier, final int entry) {
		command(player -> player.issueImmediateOrder(this.hero.getHandleId(), talents().getHandleId(),
				OrderIds.talentChoice(tier, entry), false));
	}

	private boolean has(final CUnit unit, final String ability) {
		return unit.getAbilityByRawcode(War3ID.fromString(ability)) != null;
	}

	@Test
	void theDataNamesTiersAsListsOrOneEntryAField() {
		assertEquals(2, talents().getTierCount());
		assertEquals(List.of(War3ID.fromString("ATe4"), War3ID.fromString("ATe5"), War3ID.fromString("ATe6")),
				talents().getEntries(1));
		final CAbilityTalents byField = (CAbilityTalents) this.game.game.getAbilityData()
				.createAbility(War3ID.fromString("AThi"), 1);
		assertEquals(2, byField.getTierCount());
		assertEquals(List.of(War3ID.fromString("ATe1"), War3ID.fromString("ATe2")), byField.getEntries(0));
		assertEquals(List.of(War3ID.fromString("ATe4"), War3ID.fromString("ATe5")), byField.getEntries(1));
		assertEquals(2, ((CAbilityTalents) this.game.game.getAbilityData().createAbility(War3ID.fromString("AThl"), 1))
				.getTierCount());
	}

	@Test
	void aPointBuysOneEntryOfTheOpenTier() {
		choose(0, 1);
		assertEquals(-1, talents().getChoice(0));
		points(2);
		assertFalse(talents().mayChoose(1, 0));
		choose(1, 0);
		choose(0, 3);
		assertEquals(2, talents().getPoints());
		assertEquals(this.bare, agility());
		choose(0, 1);
		assertEquals(1, talents().getChoice(0));
		assertEquals(1, talents().getPoints());
		assertEquals(this.bare + 10, agility());
		choose(0, 0);
		assertEquals(1, talents().getPoints());
		choose(1, 2);
		assertEquals(0, talents().getPoints());
		assertEquals(this.bare + 310, agility());
		points(1);
		choose(2, 0);
		assertEquals(1, talents().getPoints());
	}

	@Test
	void anotherPlayerChoosesNothingAndMovesNothing() {
		points(2);
		final CItem ring = carried("xr01");
		final int hero = this.hero.getHandleId();
		for (int player = 1; player < 3; player++) {
			final int index = player;
			both(played -> {
				final CPlayerUnitOrderExecutor orders = new CPlayerUnitOrderExecutor(played.game, index);
				orders.issueImmediateOrder(hero, talents().getHandleId(), OrderIds.talentChoice(0, 1), false);
				orders.issueTargetOrder(hero, this.hero.getInventoryData().getHandleId(), OrderIds.itemdrag03, ring.getHandleId(),
						false);
			});
			steps(1);
		}
		assertEquals(-1, talents().getChoice(0));
		assertEquals(0, this.hero.getInventoryData().getSlot(ring));
	}

	@Test
	void theOrderInterruptsNothing() {
		points(1);
		command(player -> player.issuePointOrder(this.hero.getHandleId(), ContinuedGame.ability(this.hero, "CAbilityMove"),
				OrderIds.move, X + 600, Y, false));
		choose(0, 0);
		steps(60);
		assertEquals(X + 600, this.hero.getX(), 20);
		assertEquals(0, talents().getChoice(0));
	}

	@Test
	void anEntryStandsInForASkillUntilItIsTakenBack() {
		both(played -> {
			final CUnit unit = played.unit(HERO, 0, 0);
			unit.getHeroData().selectHeroSkill(played.game, unit, War3ID.fromString("AHds"));
		});
		points(1);
		choose(0, 2);
		assertFalse(has(this.hero, "AHds"));
		assertTrue(has(this.hero, "AHd2"));
		both(played -> played.call("BlzResetUnitTalents", played.unit(HERO, 0, 0)));
		steps(1);
		assertTrue(has(this.hero, "AHds"));
		assertFalse(has(this.hero, "AHd2"));
		assertEquals(1, talents().getPoints());
		assertEquals(-1, talents().getChoice(0));
		choose(0, 0);
		assertEquals(this.bare + 1, agility());
	}

	@Test
	void aSavedGameHasThem() throws IOException {
		points(3);
		choose(0, 1);
		saveAndLoad();
		assertEquals(2, talents().getPoints());
		assertEquals(1, talents().getChoice(0));
		choose(1, 0);
		assertEquals(this.bare + 110, agility());
		both(played -> played.call("BlzResetUnitTalents", played.unit(HERO, 0, 0)));
		steps(1);
		assertEquals(this.bare, agility());
		assertEquals(3, talents().getPoints());
	}

	@Test
	void theyGoWithTheHeroIntoTheNextMap() throws Exception {
		points(3);
		choose(0, 1);
		choose(1, 0);
		final CUnit next = nextMap();
		final CAbilityTalents talents = CAbilityTalents.of(next);
		assertEquals(1, talents.getPoints());
		assertEquals(1, talents.getChoice(0));
		assertEquals(0, talents.getChoice(1));
		assertEquals(this.bare + 110, Integer.parseInt(this.game.call("GetHeroAgi", next, true).toString()));
	}

	@Test
	void anotherFormOfTheHeroKeepsThem() {
		points(1);
		choose(0, 1);
		both(played -> played.unit(HERO, 0, 0).setTypeId(played.game, War3ID.fromString("Xh01"), true));
		steps(1);
		assertNotNull(CAbilityTalents.of(this.game.unit("Xh01", 0, 0)));
		both(played -> played.unit("Xh01", 0, 0).setTypeId(played.game, War3ID.fromString(HERO), true));
		steps(1);
		assertEquals(this.bare + 10, agility());
		assertEquals(1, talents().getChoice(0));
	}

	@Test
	void aTomeGivesPointsWhenItIsPickedUpOrUsed() throws IOException {
		final CItem tome = item("xt01");
		command(player -> player.issueTargetOrder(this.hero.getHandleId(), this.hero.getInventoryData().getHandleId(),
				OrderIds.getitem, tome.getHandleId(), false));
		steps(5);
		assertEquals(2, talents().getPoints());
		assertTrue(tome.isDead());
		final int carried = item("xt02").getHandleId();
		both(played -> played.call("UnitAddItem", played.unit(HERO, 0, 0), played.game.getWidget(carried)));
		saveAndLoad();
		assertEquals(2, talents().getPoints());
		command(player -> player.issueImmediateOrder(this.hero.getHandleId(), this.hero.getInventoryData().getHandleId(),
				OrderIds.itemuse00, false));
		assertEquals(4, talents().getPoints());
		assertNull(this.hero.getInventoryData().getItemInSlot(0));
	}

	@Test
	void aTomeIsNotSpentByAHeroWithoutTalents() {
		both(played -> played.place("Xh01", 0, X, Y + 300));
		final CUnit other = this.game.unit("Xh01", 0, 0);
		final CItem tome = item("xt02");
		both(played -> played.call("UnitAddItem", played.unit("Xh01", 0, 0), played.game.getWidget(tome.getHandleId())));
		command(player -> player.issueImmediateOrder(other.getHandleId(), other.getInventoryData().getHandleId(),
				OrderIds.itemuse00, false));
		assertEquals(tome, other.getInventoryData().getItemInSlot(0));
		assertEquals(1, tome.getCharges());
	}

	@Test
	void aHeroWithoutThemHasNone() {
		both(played -> played.place("Xh01", 0, X, Y + 300));
		assertNull(CAbilityTalents.of(this.game.unit("Xh01", 0, 0)));
	}
}
