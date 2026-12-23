package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static com.etheller.warsmash.viewer5.handlers.w3x.simulation.ProductionTestGame.FOOTMAN;
import static com.etheller.warsmash.viewer5.handlers.w3x.simulation.ProductionTestGame.PEASANT;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.jass.ai.AIController;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;

/** When a training order is refused for food, and how a queued unit waits for it. */
class TrainingQueueFoodTest {
	private ProductionTestGame game;
	private CPlayer player;
	private CUnit trainer;

	@BeforeEach
	void buildGame() {
		this.game = ProductionTestGame.create();
		this.player = this.game.player();
		this.trainer = this.game.addTrainer(PEASANT, FOOTMAN);
	}

	private void food(final int used, final int made) {
		this.player.setFoodCap(made);
		this.player.setFoodUsed(used);
	}

	private void queueTwoPeasantsWithFoodForOne() {
		food(19, 20);
		assertNull(this.game.train(this.trainer, PEASANT));
		assertNull(this.game.train(this.trainer, PEASANT));
	}

	@Test
	void overTheCeilingTheFoodLimitIsNamedEvenIfFarmsAreMissingToo() {
		food(99, 99);
		assertEquals("Maxsupply", this.game.train(this.trainer, FOOTMAN));
		assertEquals(1000, this.player.getGold());
	}

	@Test
	void anEmptyQueueRefusesAUnitWithoutFood() {
		food(20, 20);
		assertEquals("Nofood", this.game.train(this.trainer, PEASANT));
		assertEquals(1000, this.player.getGold());
	}

	@Test
	void aUnitBehindAnotherIsAcceptedAndPaidWithoutFoodAndWaits() {
		queueTwoPeasantsWithFoodForOne();
		assertEquals(850, this.player.getGold());
		assertEquals(20, this.player.getFoodUsed());
		assertEquals(List.of(), this.game.log());
		this.game.update(this.trainer, 2.1f);
		assertEquals(List.of("Nofood"), this.game.log());
		assertEquals(PEASANT, this.trainer.getBuildQueue()[0]);
		this.game.update(this.trainer, 5);
		assertEquals(0f, this.trainer.getConstructionProgress());
		assertEquals(1, this.player.getTechtreeUnlocked(PEASANT));
		assertEquals(20, this.player.getFoodUsed());
	}

	@Test
	void aFinishedFarmStartsTheWaitingUnitAtOnce() {
		queueTwoPeasantsWithFoodForOne();
		this.game.update(this.trainer, 2.1f);
		this.game.log().clear();
		this.game.note(this.trainer, JassGameEventsWar3.EVENT_UNIT_TRAIN_START);
		this.player.setFoodCap(26);
		assertEquals(List.of("UNIT_TRAIN_START"), this.game.log());
		assertEquals(21, this.player.getFoodUsed());
		this.game.update(this.trainer, 2.1f);
		assertEquals(2, this.player.getTechtreeUnlocked(PEASANT));
	}

	@Test
	void theCeilingIsTestedBehindAnotherUnitToo() {
		food(97, 100);
		assertNull(this.game.train(this.trainer, FOOTMAN));
		assertEquals(99, this.player.getFoodUsed());
		assertEquals("Maxsupply", this.game.train(this.trainer, FOOTMAN));
		assertNull(this.game.train(this.trainer, PEASANT));
		assertEquals(1000 - 135 - 75, this.player.getGold());
	}

	@Test
	void withoutAFoodLimitNothingIsRefused() {
		food(100, 20);
		this.player.setCheat(CReleaseCheats.NO_FOOD_LIMIT, true);
		assertNull(this.game.train(this.trainer, FOOTMAN));
		assertNull(this.game.train(this.trainer, FOOTMAN));
	}

	@Test
	void aUnitThatWaitedForFoodStaysCountedAsInProgressUntilItIsDone() {
		queueTwoPeasantsWithFoodForOne();
		assertEquals(2, this.player.getTechtreeInProgress(PEASANT));
		this.game.update(this.trainer, 2.1f);
		assertEquals(1, this.player.getTechtreeInProgress(PEASANT));
		this.player.setFoodCap(26);
		assertEquals(1, this.player.getTechtreeInProgress(PEASANT));
		this.game.update(this.trainer, 2.1f);
		assertEquals(0, this.player.getTechtreeInProgress(PEASANT));
	}

	@Test
	void aUnitCancelledWhileItWaitsGivesBackItsPriceButNoFood() {
		queueTwoPeasantsWithFoodForOne();
		this.game.update(this.trainer, 2.1f);
		this.trainer.cancelBuildQueueItem(this.game, 0);
		assertEquals(925, this.player.getGold());
		assertEquals(20, this.player.getFoodUsed());
		assertEquals(0, this.player.getTechtreeInProgress(PEASANT));
	}

	@Test
	void aBuildingThatDiesWithAUnitWaitingGivesBackNoFood() {
		queueTwoPeasantsWithFoodForOne();
		this.game.update(this.trainer, 2.1f);
		this.trainer.kill(this.game);
		assertEquals(20, this.player.getFoodUsed());
		assertEquals(0, this.player.getTechtreeInProgress(PEASANT));
	}

	@Test
	void aUnitCancelledInTrainingGivesBackItsFood() {
		food(10, 20);
		assertNull(this.game.train(this.trainer, FOOTMAN));
		assertEquals(12, this.player.getFoodUsed());
		this.trainer.cancelBuildQueueItem(this.game, 0);
		assertEquals(10, this.player.getFoodUsed());
	}

	private CUnit trainerWithAPeasantWaiting() {
		queueTwoPeasantsWithFoodForOne();
		this.game.update(this.trainer, 2.1f);
		this.game.log().clear();
		this.game.note(this.trainer, JassGameEventsWar3.EVENT_UNIT_TRAIN_START);
		return this.trainer;
	}

	@Test
	void aRemovedBuildingNoLongerWaitsForFood() {
		trainerWithAPeasantWaiting();
		this.game.removeUnit(this.trainer);
		this.player.setFoodCap(26);
		assertEquals(20, this.player.getFoodUsed());
		TestObjects.call(this.game, "finishAddingNewUnits", new Class<?>[0]);
		this.player.setFoodCap(32);
		assertEquals(20, this.player.getFoodUsed());
		assertEquals(List.of(), this.game.log());
	}

	@Test
	void aRemovedBuildingIsOffTheWaitingListEvenIfNoFoodComes() {
		trainerWithAPeasantWaiting();
		this.game.removeUnit(this.trainer);
		TestObjects.call(this.game, "finishAddingNewUnits", new Class<?>[0]);
		assertTrue(((Map<?, ?>) TestObjects.get(this.player, "foodWaiters")).isEmpty());
	}

	@Test
	void aBuildingGivenAwayNoLongerWaitsForFood() {
		trainerWithAPeasantWaiting();
		final CPlayer newOwner = this.game.getPlayer(1);
		newOwner.initFoodCapCeiling(100);
		newOwner.setFoodCap(10);
		CUnitOwnership.changeOwner(this.trainer, this.game, 1, false);
		assertEquals(0, this.player.getTechtreeInProgress(PEASANT));
		assertEquals(0, newOwner.getTechtreeInProgress(PEASANT));
		this.player.setFoodCap(50);
		newOwner.setFoodCap(20);
		assertEquals(20, this.player.getFoodUsed());
		assertEquals(0, newOwner.getFoodUsed());
		assertEquals(List.of(), this.game.log());
	}

	@Test
	void theFoodOfAUnitInTrainingComesBackWhenTheBuildingIsGivenAway() {
		food(10, 20);
		final int gold = this.player.getGold();
		assertNull(this.game.train(this.trainer, FOOTMAN));
		assertNull(this.game.train(this.trainer, PEASANT));
		CUnitOwnership.changeOwner(this.trainer, this.game, 1, false);
		final CPlayer newOwner = this.game.getPlayer(1);
		assertEquals(gold, this.player.getGold());
		assertEquals(10, this.player.getFoodUsed());
		assertEquals(0, this.player.getTechtreeInProgress(FOOTMAN));
		assertEquals(0, this.player.getTechtreeInProgress(PEASANT));
		assertEquals(0, newOwner.getFoodUsed());
		assertEquals(0, newOwner.getTechtreeInProgress(FOOTMAN));
		assertEquals(0, newOwner.getTechtreeInProgress(PEASANT));
	}

	/** What a computer player's script gets when it asks for units of the type. */
	private int trainByComputer(final War3ID typeId, final int quantity) throws ReflectiveOperationException {
		final AIController ai = TestObjects.allocate(AIController.class);
		TestObjects.set(ai, "simulation", this.game);
		TestObjects.set(ai, "player", this.player);
		TestObjects.set(ai, "countCache", new HashMap<>());
		final Method train = Class.forName("com.etheller.warsmash.parsers.jass.ai.AIProduction")
				.getDeclaredMethod("train", AIController.class, List.class, int.class, int.class);
		train.setAccessible(true);
		return (Integer) train.invoke(null, ai, List.of(this.trainer), typeId.getValue(), quantity);
	}

	@Test
	void aComputerPlayerPaysForNoUnitItHasNoFoodFor() throws ReflectiveOperationException {
		food(19, 20);
		// it trains on an idle building only, so nothing is ever queued behind another unit
		assertEquals(1, trainByComputer(PEASANT, 3));
		assertEquals(925, this.player.getGold());
		assertEquals(1, this.player.getTechtreeInProgress(PEASANT));
		this.game.update(this.trainer, 2.1f);
		assertEquals(0, trainByComputer(PEASANT, 1));
		assertEquals(925, this.player.getGold());
		this.player.setFoodCap(22);
		assertEquals(1, trainByComputer(PEASANT, 1));
		assertEquals(850, this.player.getGold());
	}
}
