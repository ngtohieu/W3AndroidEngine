package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static com.etheller.warsmash.viewer5.handlers.w3x.simulation.ProductionTestGame.FOOTMAN;
import static com.etheller.warsmash.viewer5.handlers.w3x.simulation.ProductionTestGame.RIFLEMAN;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;

/** The order in which deaths and cancelled training reach a player's and a unit's own triggers. */
class ProductionEventOrderTest {
	private ProductionTestGame game;

	@BeforeEach
	void buildGame() {
		this.game = ProductionTestGame.create();
		this.game.player().setFoodCap(50);
	}

	private CUnit trainerWithTwoQueued() {
		final CUnit trainer = this.game.addTrainer(FOOTMAN, RIFLEMAN);
		assertNull(this.game.train(trainer, FOOTMAN));
		assertNull(this.game.train(trainer, RIFLEMAN));
		for (final String step : new String[] { "START", "CANCEL" }) {
			this.game.note(trainer, JassGameEventsWar3.valueOf("EVENT_UNIT_TRAIN_" + step));
			this.game.note(JassGameEventsWar3.valueOf("EVENT_PLAYER_UNIT_TRAIN_" + step));
		}
		return trainer;
	}

	@Test
	void aDeathReachesThePlayersTriggersBeforeTheUnitsOwn() {
		final CUnit footman = this.game.addUnit(FOOTMAN);
		this.game.note(footman, JassGameEventsWar3.EVENT_UNIT_DEATH);
		this.game.note(JassGameEventsWar3.EVENT_PLAYER_UNIT_DEATH);
		footman.kill(this.game);
		assertEquals(List.of("PLAYER_UNIT_DEATH gold 1000", "UNIT_DEATH"), this.game.log());
	}

	@Test
	void cancellingTheFrontItemRefundsItBeforeTheNextOneStarts() {
		trainerWithTwoQueued().cancelBuildQueueItem(this.game, 0);
		assertEquals(List.of("PLAYER_UNIT_TRAIN_CANCEL gold 660", "UNIT_TRAIN_CANCEL",
				"PLAYER_UNIT_TRAIN_START gold 795", "UNIT_TRAIN_START"), this.game.log());
	}

	@Test
	void cancellingAnItemFurtherBackStartsNothing() {
		trainerWithTwoQueued().cancelBuildQueueItem(this.game, 1);
		assertEquals(List.of("PLAYER_UNIT_TRAIN_CANCEL gold 660", "UNIT_TRAIN_CANCEL"), this.game.log());
		assertEquals(865, this.game.player().getGold());
	}
}
