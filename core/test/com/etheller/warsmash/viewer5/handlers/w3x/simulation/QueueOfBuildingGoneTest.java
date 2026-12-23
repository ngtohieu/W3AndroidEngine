package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static com.etheller.warsmash.viewer5.handlers.w3x.simulation.ProductionTestGame.FOOTMAN;
import static com.etheller.warsmash.viewer5.handlers.w3x.simulation.ProductionTestGame.PEASANT;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CPrimaryAttribute;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;

/** What a building has queued is paid back when a script removes the building or gives it away. */
class QueueOfBuildingGoneTest {
	private static final int HERO_FOOD = 2;

	private ProductionTestGame game;
	private CPlayer player;
	private CPlayer other;
	private CUnit trainer;

	@BeforeEach
	void buildGame() {
		this.game = ProductionTestGame.create();
		this.player = this.game.player();
		this.other = this.game.getPlayer(1);
		this.other.initFoodCapCeiling(100);
		this.player.setFoodCap(20);
		this.other.setFoodCap(20);
		this.player.setFoodUsed(10);
		this.trainer = this.game.addTrainer(PEASANT, FOOTMAN);
	}

	private void remove(final CUnit unit) {
		this.game.removeUnit(unit);
		TestObjects.call(this.game, "finishAddingNewUnits", new Class<?>[0]);
	}

	/** A dead hero of the first player that its building is bringing back. */
	private CUnit heroBeingRevived() {
		final CUnit hero = heroInTheQueue();
		assertEquals(10 + HERO_FOOD, this.player.getFoodUsed());
		return hero;
	}

	@SuppressWarnings("unchecked")
	private CUnit heroInTheQueue() {
		final CUnitType type = this.game.getUnitData().getUnitType(FOOTMAN);
		TestObjects.set(type, "primaryAttribute", CPrimaryAttribute.STRENGTH);
		TestObjects.set(type, "heroProperNames", List.of());
		TestObjects.set(this.game.getGameplayConstants(), "reviveTimeFactor", 1f);
		TestObjects.set(this.game.getGameplayConstants(), "reviveMaxTimeFactor", 1f);
		final CUnit hero = this.game.addUnit(FOOTMAN);
		((Map<Integer, CUnit>) TestObjects.get(this.game, "handleIdToUnit")).put(hero.getHandleId(), hero);
		hero.setUnitSpecificAttacks(new ArrayList<>());
		hero.add(this.game, new CAbilityHero(900, List.<War3ID>of()));
		CUnitProduction.queueRevivingHero(this.trainer, this.game, hero);
		return hero;
	}

	@Test
	void aRemovedBuildingPaysItsQueueBack() {
		final int gold = this.player.getGold();
		assertNull(this.game.train(this.trainer, FOOTMAN));
		assertNull(this.game.train(this.trainer, PEASANT));
		remove(this.trainer);
		assertEquals(0, this.player.getTechtreeInProgress(FOOTMAN));
		assertEquals(0, this.player.getTechtreeInProgress(PEASANT));
		assertEquals(10, this.player.getFoodUsed());
		assertEquals(gold, this.player.getGold());
	}

	@Test
	void theFoodOfARemovedBuildingStartsWhatAnotherOneHasWaiting() {
		final CUnit waiting = this.game.addTrainer(PEASANT, FOOTMAN);
		this.player.setFoodUsed(17);
		assertNull(this.game.train(waiting, PEASANT));
		assertNull(this.game.train(waiting, FOOTMAN));
		assertNull(this.game.train(this.trainer, FOOTMAN));
		this.game.update(waiting, 2.1f);
		this.game.note(waiting, JassGameEventsWar3.EVENT_UNIT_TRAIN_START);
		this.game.log().clear();
		remove(this.trainer);
		assertEquals(List.of("UNIT_TRAIN_START"), this.game.log());
		assertEquals(20, this.player.getFoodUsed());
	}

	@Test
	void aBuildingRemovedWhenItsUnitIsDoneKeepsTheFoodOfThatUnit() {
		assertNull(this.game.train(this.trainer, FOOTMAN));
		assertNull(this.game.train(this.trainer, PEASANT));
		this.game.on(this.trainer, JassGameEventsWar3.EVENT_UNIT_TRAIN_FINISH, () -> this.game.removeUnit(this.trainer));
		this.game.update(this.trainer, 2.1f);
		TestObjects.call(this.game, "finishAddingNewUnits", new Class<?>[0]);
		assertEquals(12, this.player.getFoodUsed());
		assertEquals(0, this.player.getTechtreeInProgress(FOOTMAN));
		assertEquals(0, this.player.getTechtreeInProgress(PEASANT));
	}

	@Test
	void aBuildingGivenAwayWhenItsUnitIsDoneTakesNothingAlong() {
		assertNull(this.game.train(this.trainer, FOOTMAN));
		assertNull(this.game.train(this.trainer, PEASANT));
		this.game.on(this.trainer, JassGameEventsWar3.EVENT_UNIT_TRAIN_FINISH,
				() -> CUnitOwnership.changeOwner(this.trainer, this.game, 1, false));
		this.game.update(this.trainer, 2.1f);
		assertEquals(12, this.player.getFoodUsed());
		assertEquals(0, this.player.getTechtreeInProgress(PEASANT));
		assertEquals(0, this.other.getFoodUsed());
		assertEquals(0, this.other.getTechtreeInProgress(FOOTMAN));
		assertEquals(0, this.other.getTechtreeInProgress(PEASANT));
	}

	@Test
	void aBuildingGivenAwayRevivesNoHeroOfItsFormerOwner() {
		final int gold = this.player.getGold();
		final CUnit hero = heroBeingRevived();
		CUnitOwnership.changeOwner(this.trainer, this.game, 1, false);
		assertEquals(gold, this.player.getGold());
		assertEquals(10, this.player.getFoodUsed());
		assertEquals(0, this.other.getFoodUsed());
		assertFalse(hero.getHeroData().isReviving(), "another altar can revive it");
	}

	@Test
	void aRemovedBuildingGivesBackTheFoodOfTheHeroItRevives() {
		final CUnit hero = heroBeingRevived();
		assertTrue(hero.getHeroData().isReviving());
		remove(this.trainer);
		assertEquals(10, this.player.getFoodUsed());
		assertFalse(hero.getHeroData().isReviving(), "another altar can revive it");
	}

	/** The units of a defeated player are removed one by one, his dead heroes too. */
	@Test
	void aRemovedHeroIsNoLongerRevived() {
		final CUnit hero = heroBeingRevived();
		assertNull(this.game.train(this.trainer, FOOTMAN));
		remove(hero);
		assertEquals(12, this.player.getFoodUsed(), "the food of the footman whose turn it is");
		assertFalse(hero.getHeroData().isReviving());
		this.game.update(this.trainer, 1.5f);
		assertEquals(1, this.player.getTechtreeInProgress(FOOTMAN), "a footman takes two seconds");
		this.game.update(this.trainer, 1f);
		assertEquals(0, this.player.getTechtreeInProgress(FOOTMAN));
		assertEquals(12, this.player.getFoodUsed());
	}

	@Test
	void aRemovedHeroGoesOutOfTheMiddleOfTheQueue() {
		assertNull(this.game.train(this.trainer, FOOTMAN));
		final CUnit hero = heroInTheQueue();
		assertNull(this.game.train(this.trainer, PEASANT));
		this.game.update(this.trainer, 1f);
		remove(hero);
		this.game.update(this.trainer, 1.1f);
		assertEquals(0, this.player.getTechtreeInProgress(FOOTMAN), "the first one goes on where it was");
		this.game.update(this.trainer, 2.1f);
		assertEquals(0, this.player.getTechtreeInProgress(PEASANT));
	}

	@Test
	void aRevivalInTheSameHandsKeepsItsFood() {
		heroBeingRevived();
		this.game.update(this.trainer, 2.1f);
		assertEquals(10 + HERO_FOOD, this.player.getFoodUsed());
	}

	@Test
	void aHeroInARemovedBuildingCanBeRevivedElsewhere() {
		final CUnit hero = heroBeingRevived();
		assertTrue(hero.getHeroData().isReviving());
		remove(this.trainer);
		assertFalse(hero.getHeroData().isReviving());
	}
}
