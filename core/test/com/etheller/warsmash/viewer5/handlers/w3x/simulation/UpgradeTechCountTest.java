package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static com.etheller.warsmash.viewer5.handlers.w3x.simulation.ProductionTestGame.KEEP;
import static com.etheller.warsmash.viewer5.handlers.w3x.simulation.ProductionTestGame.TOWN_HALL;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.CAbilityBuildInProgress;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;

/** What a player's techtree counts when a building is lost while it is built or upgraded. */
class UpgradeTechCountTest {
	private ProductionTestGame game;
	private CPlayer player;

	@BeforeEach
	void buildGame() {
		this.game = ProductionTestGame.create();
		this.player = this.game.player();
	}

	private CUnit upgradingTownHall() {
		final CUnit townHall = this.game.addBuilding(TOWN_HALL);
		townHall.beginUpgrade(this.game, KEEP);
		this.game.update(townHall, ProductionTestGame.BUILD_SECONDS / 2);
		assertCounts(this.player, KEEP, 0, 1);
		assertCounts(this.player, TOWN_HALL, 1, 0);
		return townHall;
	}

	private CUnit unfinishedTownHall() {
		final CUnit townHall = this.game.addUnit(TOWN_HALL);
		townHall.setConstructing(true);
		townHall.add(this.game, new CAbilityBuildInProgress(500));
		this.player.addTechtreeInProgress(this.game, TOWN_HALL);
		return townHall;
	}

	private static void assertCounts(final CPlayer player, final War3ID type, final int finished,
			final int inProgress) {
		assertEquals(finished, player.getTechtreeUnlocked(type), type + " finished");
		assertEquals(inProgress, player.getTechtreeInProgress(type), type + " in progress");
	}

	@Test
	void aBuildingKilledWhileUpgradingCountsAsNeitherType() {
		final CUnit townHall = upgradingTownHall();
		final int gold = this.player.getGold();
		this.game.note(townHall, JassGameEventsWar3.EVENT_UNIT_UPGRADE_CANCEL);
		townHall.kill(this.game);
		assertCounts(this.player, KEEP, 0, 0);
		assertCounts(this.player, TOWN_HALL, 0, 0);
		assertEquals(List.of(), this.game.log());
		assertEquals(gold, this.player.getGold());
	}

	@Test
	void aBuildingRemovedWhileUpgradingCountsAsNeitherType() {
		upgradingTownHall().onRemove(this.game);
		assertCounts(this.player, KEEP, 0, 0);
		assertCounts(this.player, TOWN_HALL, 0, 0);
	}

	@Test
	void aBuildingGivenAwayWhileUpgradingIsCountedForItsNewOwnerOnly() {
		CUnitOwnership.changeOwner(upgradingTownHall(), this.game, 1, false);
		assertCounts(this.player, KEEP, 0, 0);
		assertCounts(this.player, TOWN_HALL, 0, 0);
		assertCounts(this.game.getPlayer(1), KEEP, 0, 1);
		assertCounts(this.game.getPlayer(1), TOWN_HALL, 1, 0);
	}

	@Test
	void anUnfinishedBuildingIsTakenBackOnceWhenKilledOrRemoved() {
		unfinishedTownHall().kill(this.game);
		assertCounts(this.player, TOWN_HALL, 0, 0);
		unfinishedTownHall().onRemove(this.game);
		assertCounts(this.player, TOWN_HALL, 0, 0);
	}

	@Test
	void aFinishedBuildingIsTakenBackWhenKilled() {
		this.game.addBuilding(TOWN_HALL).kill(this.game);
		assertCounts(this.player, TOWN_HALL, 0, 0);
	}
}
