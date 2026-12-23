package com.etheller.warsmash.parsers.jass.ai;

import static com.etheller.warsmash.parsers.jass.ai.ComputerPlayerNativesTest.run;
import static com.etheller.warsmash.parsers.jass.ai.ComputerPlayerNativesTest.unit;
import static com.etheller.warsmash.parsers.jass.ai.CreepCampStatesTest.CREEPS;
import static com.etheller.warsmash.parsers.jass.ai.CreepCampStatesTest.DAY;
import static com.etheller.warsmash.parsers.jass.ai.CreepCampStatesTest.hit;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.trigger.Trigger;
import com.etheller.warsmash.parsers.jass.scope.CommonTriggerExecutionScope;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;

/**
 * What a creep leaves: its bounty, and the items of the trigger a map keeps for each placed creep, which runs when the
 * creep dies or changes its owner and destroys itself.
 */
class CreepRewardsTest {
	private static final int BOUNTY = 10;

	private CSimulation game;
	private CUnit creep;
	private CUnit killer;
	private int drops;
	private int gold;

	@BeforeEach
	void setUp() throws Exception {
		this.game = CreepCampStatesTest.newGame(DAY,
				CreepCampStatesTest.creep("rich") + "bountyplus=" + BOUNTY + "\nbountydice=0\nbountysides=0\n", "");
		this.creep = unit(this.game, "rich", CREEPS, 3000, 3000);
		this.killer = unit(this.game, "ha01", 0, 6000, 3000);
		this.drops = 0;
		final Trigger trigger = new Trigger();
		trigger.addAction((arguments, globalScope, triggerScope) -> {
			final CommonTriggerExecutionScope scope = CommonTriggerExecutionScope.of(triggerScope);
			if ((scope.getChangingUnit() == null) || (scope.getChangingUnitPrevOwner().getId() == CREEPS)) {
				this.drops++;
			}
			trigger.destroy();
			return null;
		});
		this.creep.addEvent(this.game.getGlobalScope(), trigger, JassGameEventsWar3.EVENT_UNIT_DEATH);
		this.creep.addEvent(this.game.getGlobalScope(), trigger, JassGameEventsWar3.EVENT_UNIT_CHANGE_OWNER);
		run(this.game, 5);
		this.gold = this.game.getPlayer(0).getGold();
	}

	private void assertRewards(final int expectedDrops, final int expectedGold) {
		run(this.game, 5);
		assertEquals(expectedDrops, this.drops);
		assertEquals(expectedGold, this.game.getPlayer(0).getGold() - this.gold);
	}

	private void slay() {
		hit(this.game, this.killer, this.creep, 10000);
	}

	@Test
	void anEnemysKillPaysAndDropsOnce() {
		slay();
		slay();
		assertRewards(1, BOUNTY);
	}

	@Test
	void aKillWithoutASourcePaysNobodyAndDrops() {
		this.creep.kill(this.game);
		assertRewards(1, 0);
	}

	@Test
	void anIllusionsKillPaysItsOwner() {
		this.killer.makeIllusion(this.game, 1, 1, War3ID.fromString("BIil"));
		slay();
		assertRewards(1, BOUNTY);
	}

	@Test
	void aKillByAFriendOfTheCreepsPaysNothingAndDrops() {
		this.game.getPlayer(0).setAlliance(CREEPS, CAllianceType.PASSIVE, true);
		slay();
		assertRewards(1, 0);
	}

	@Test
	void aRemovedCreepLeavesNothing() {
		this.game.removeUnit(this.creep);
		assertRewards(0, 0);
	}

	@Test
	void anExplodingCreepPaysAndDropsOnce() {
		this.creep.setExplodesOnDeath(true);
		slay();
		assertRewards(1, BOUNTY);
	}

	@Test
	void aCreepGivenAwayDropsThenAndNothingWhenItDies() {
		this.creep.changeOwner(this.game, 1, true);
		assertRewards(1, 0);
		slay();
		assertRewards(1, 0);
	}

	@Test
	void aCreepBroughtBackDropsNothingMore() {
		slay();
		this.creep.resurrect(this.game);
		run(this.game, 5);
		this.creep.kill(this.game);
		assertRewards(1, BOUNTY);
	}
}
