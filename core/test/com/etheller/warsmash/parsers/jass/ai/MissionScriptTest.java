package com.etheller.warsmash.parsers.jass.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** What the natives do that the script of a mission's computer player calls to send its waves. */
class MissionScriptTest {
	private static final int SECOND = 20;
	private static final War3ID FIGHTER = AIPlayersWorld.id('a', "Foo");

	private AIPlayersWorld world;

	/** The script of the first player calls these lines one after the other; the second player has a hall and no script. */
	private AIController run(final String... lines) throws Exception {
		this.world = AIPlayersWorld.withScripts("function main takes nothing returns nothing\ncall SetCampaignAI()\n"
				+ "call StopGathering()\ncall CreateCaptains()\ncall Sleep(5)\n" + String.join("\n", lines) + "\nendfunction\n",
				null);
		return this.world.ai.get(0).getController();
	}

	@AfterEach
	void noCallWasBroken() {
		assertEquals(0, this.world.ai.get(0).errors());
	}

	private void seconds(final int seconds) {
		for (int i = 0; i < (seconds * SECOND); i++) {
			this.world.game.update();
		}
	}

	/** Fighters in the first player's base, in the order they are made. */
	private List<CUnit> fighters(final int count) {
		final CUnit hall = hall(0);
		final List<CUnit> fighters = new ArrayList<>();
		for (int i = 0; i < count; i++) {
			fighters.add(this.world.game.createUnit(FIGHTER, 0, hall.getX() - 500, hall.getY() + (i * 60), 0));
		}
		return fighters;
	}

	private CUnit hall(final int player) {
		for (final CUnit unit : this.world.game.getUnitsIncludingNew()) {
			if ((unit.getPlayerIndex() == player) && unit.isBuilding()) {
				return unit;
			}
		}
		throw new AssertionError("no hall");
	}

	private String indexes(final List<CUnit> fighters, final AICaptain captain) {
		final List<Integer> members = new ArrayList<>();
		for (int i = 0; i < fighters.size(); i++) {
			if (captain.isMember(fighters.get(i))) {
				members.add(i);
			}
		}
		return members.toString();
	}

	@Test
	void theInjuredAreTakenLastWhenTheyAreNotLeftOut() throws Exception {
		final AIController ai = run("call SetIgnoreInjured(false)", "call InitAssault()",
				"if AddAssault(2, @foo) then", "call Say(CaptainGroupSize())", "endif", "call Sleep(1)",
				"if AddAssault(3, @foo) then", "call Say(CaptainGroupSize())", "endif", "if not AddAssault(4, @foo) then",
				"call Say(-1)", "endif");
		final List<CUnit> fighters = fighters(3);
		// The first one is asked first.
		fighters.get(0).setLife(this.world.game, 170);
		fighters.get(1).setLife(this.world.game, 230);
		fighters.get(2).setLife(this.world.game, 230);
		seconds(5);
		this.world.game.update();
		assertEquals("[1, 2]", indexes(fighters, ai.attackCaptain));
		seconds(2);
		assertEquals("[0, 1, 2]", indexes(fighters, ai.attackCaptain));
		assertEquals(Arrays.asList(2, 3, -1), this.world.said);
	}

	@Test
	void theInjuredLeftOutCountAsThere() throws Exception {
		final AIController ai = run("call SetIgnoreInjured(true)", "call InitAssault()",
				"if AddAssault(3, @foo) then", "call Say(CaptainGroupSize())", "endif");
		final List<CUnit> fighters = fighters(3);
		fighters.get(2).setLife(this.world.game, 170);
		seconds(6);
		assertEquals("[0, 1]", indexes(fighters, ai.attackCaptain));
		assertEquals(Arrays.asList(2), this.world.said);
	}

	@Test
	void oneThatWasLeftOutIsTakenOnceTheScriptWantsTheInjured() throws Exception {
		final AIController ai = run("call SetIgnoreInjured(true)", "call InitAssault()", "call AddAssault(2, @foo)",
				"call SetIgnoreInjured(false)", "call AddAssault(2, @foo)");
		final List<CUnit> fighters = fighters(2);
		fighters.get(0).setLife(this.world.game, 100);
		seconds(6);
		assertEquals("[0, 1]", indexes(fighters, ai.attackCaptain));
		assertTrue(ai.injured.isEmpty());
	}

	@Test
	void anIllusionIsNotTaken() throws Exception {
		final AIController ai = run("call InitAssault()", "if not AddAssault(2, @foo) then",
				"call Say(CaptainGroupSize())", "endif");
		final List<CUnit> fighters = fighters(2);
		fighters.get(0).makeIllusion(this.world.game, 0, 2, null);
		seconds(6);
		assertEquals("[1]", indexes(fighters, ai.attackCaptain));
		assertEquals(Arrays.asList(1), this.world.said);
	}

	@Test
	void defendersAreTakenOnceAndNotOutOfTheAttack() throws Exception {
		final AIController ai = run("call InitAssault()", "call AddAssault(1, @foo)", "if AddDefenders(2, @foo) then",
				"call Say(1)", "endif", "if not AddDefenders(3, @foo) then", "call Say(2)", "endif");
		final List<CUnit> fighters = fighters(3);
		seconds(6);
		assertEquals("[0]", indexes(fighters, ai.attackCaptain));
		assertEquals("[1, 2]", indexes(fighters, ai.defenseCaptain));
		assertEquals(Arrays.asList(1, 2), this.world.said);
	}

	@Test
	void unitsSentToTheirDeathLeaveTheGroupAndAreSentOnce() throws Exception {
		final AIController ai = run("call InitAssault()", "call AddAssault(3, @foo)", "call SuicideUnitEx(2, @foo, 1)",
				"call Say(CaptainGroupSize())", "call SuicideUnit(5, @foo)", "call Say(CaptainGroupSize())",
				"if not AddAssault(1, @foo) then", "call Say(-1)", "endif");
		final List<CUnit> fighters = fighters(3);
		seconds(7);
		assertEquals(Arrays.asList(1, 0, -1), this.world.said);
		final CUnit enemy = hall(1);
		for (final CUnit fighter : fighters) {
			assertEquals(OrderIds.attack, fighter.getCurrentOrder().getOrderId());
			assertEquals(enemy.getX(), fighter.getCurrentOrder().getTarget(this.world.game).getX());
			assertEquals(enemy.getY(), fighter.getCurrentOrder().getTarget(this.world.game).getY());
		}
		assertTrue(ai.attackCaptain.getMembers().isEmpty());
	}

	@Test
	void aWaveAgainstAPlayerWaitsForAFullGroupOnlyWhenAsked() throws Exception {
		final AIController ai = run("call InitAssault()", "call AddAssault(3, @foo)",
				"if not SuicidePlayer(Player(1), true) then", "call Say(1)", "endif",
				"if SuicidePlayer(Player(1), false) then", "call Say(2)", "endif",
				"if not SuicidePlayer(null, false) then", "call Say(3)", "endif");
		fighters(2);
		seconds(6);
		assertEquals(Arrays.asList(1, 2, 3), this.world.said);
		assertEquals(hall(1), ai.attackCaptain.getGoalUnit());
	}

	/** Measured with a campaign's script, at 100, 60 and 30 % of life: the wave does not go on from building to building. */
	@Test
	void aWaveGoesHomeOnceItsBuildingHasFallenWhateverItsLife() throws Exception {
		for (final float share : new float[] { 1, 0.6f, 0.3f }) {
			for (final boolean campaign : new boolean[] { true, false }) {
				final AIController ai = run("call SetIgnoreInjured(false)", "call InitAssault()", "call AddAssault(3, @foo)",
						"call SuicidePlayer(Player(1), false)", "call Sleep(10000)");
				ai.setCampaign(campaign);
				final List<CUnit> fighters = fighters(3);
				seconds(7);
				final CUnit target = ai.attackCaptain.getGoalUnit();
				assertTrue(target.isBuilding() && (target.getPlayerIndex() == 1));
				final CUnit other = this.world.game.createUnit(target.getTypeId(), 1, target.getX(), target.getY() - 2000, 270);
				for (final CUnit fighter : fighters) {
					fighter.setPoint(target.getX() - 400, target.getY(), this.world.game.getWorldCollision(),
							this.world.game.getRegionManager());
					fighter.setLife(this.world.game, fighter.getMaximumLife() * share);
				}
				for (final CUnit unit : new ArrayList<>(this.world.game.getUnits())) {
					if ((unit.getPlayerIndex() == 1) && (unit != target) && (unit != other)) {
						this.world.game.removeUnit(unit);
					}
				}
				seconds(3);
				assertEquals(target, ai.attackCaptain.getGoalUnit());
				target.kill(this.world.game);
				seconds(2);
				final String wave = share + (campaign ? " campaign" : " melee");
				assertFalse(ai.attackCaptain.hasGoal(), wave);
				final float left = distanceHome(ai, fighters);
				seconds(5);
				assertTrue(distanceHome(ai, fighters) < (left - 500), wave);
				assertEquals(other.getMaximumLife(), other.getLife(), wave);
			}
		}
	}

	private static float distanceHome(final AIController ai, final List<CUnit> fighters) {
		float farthest = 0;
		for (final CUnit fighter : fighters) {
			farthest = Math.max(farthest, (float) fighter.distance(ai.attackCaptain.getHomeX(), ai.attackCaptain.getHomeY()));
		}
		return farthest;
	}

	@Test
	void theCaptainsHomeIsWhereTheScriptPutsIt() throws Exception {
		final AIController ai = run("call SetCaptainHome(1, 5000, 5200)", "call SetCaptainHome(2, 4000, 4200)", "call Sleep(1)",
				"call SetCaptainHome(3, 3000, 3200)", "call Sleep(1)", "call ShiftTownSpot(2000, 2200)", "call Sleep(1)",
				"call ResetCaptainLocs()");
		this.world.game.update();
		final String own = homes(ai);
		seconds(5);
		this.world.game.update();
		assertEquals("5000,5200 4000,4200", homes(ai));
		seconds(1);
		assertEquals("3000,3200 3000,3200", homes(ai));
		seconds(1);
		assertEquals("2000,2200 2000,2200", homes(ai));
		seconds(1);
		assertEquals(own, homes(ai));
	}

	@Test
	void aMineMadeInTheVeryStepOfCreateCaptainsCountsForTheHomes() throws Exception {
		final AIController ai = run("call Sleep(100)");
		seconds(1);
		final CUnit hall = hall(0);
		final CUnit first = ai.towns.get(0).getMine();
		first.kill(this.world.game);
		seconds(3);
		ai.createCaptains();
		assertEquals((int) hall.getX() + "," + (int) hall.getY() + " " + (int) hall.getX() + "," + (int) hall.getY(),
				homes(ai));

		final CUnit mine = this.world.game.createUnit(first.getTypeId(), first.getPlayerIndex(), hall.getX(),
				hall.getY() + 800, 270);
		mine.setGold(12500);
		ai.createCaptains();
		assertEquals((int) hall.getX() + "," + (int) (hall.getY() - 300) + " " + (int) hall.getX() + ","
				+ (int) ((hall.getY() + mine.getY()) / 2), homes(ai));
	}

	@Test
	void aMineMadeInTheVeryStepOfTheFirstCreateCaptainsIsTheTowns() throws Exception {
		final AIController ai = run("call Sleep(100)");
		seconds(1);
		final CUnit hall = hall(0);
		final CUnit first = ai.towns.get(0).getMine();
		first.kill(this.world.game);
		seconds(3);
		ai.towns.clear();
		final CUnit mine = this.world.game.createUnit(first.getTypeId(), first.getPlayerIndex(), hall.getX(),
				hall.getY() + 800, 270);
		mine.setGold(12500);
		ai.createCaptains();
		assertEquals(mine, ai.towns.get(0).getMine());
	}

	private static String homes(final AIController ai) {
		return (int) ai.attackCaptain.getHomeX() + "," + (int) ai.attackCaptain.getHomeY() + " "
				+ (int) ai.defenseCaptain.getHomeX() + "," + (int) ai.defenseCaptain.getHomeY();
	}

	@Test
	void theGroupIsPutWhereItsCaptainIsTeleported() throws Exception {
		run("call InitAssault()", "call AddAssault(2, @foo)", "call TeleportCaptain(6100, 9000)");
		final List<CUnit> fighters = fighters(3);
		seconds(5);
		this.world.game.update();
		int there = 0;
		for (final CUnit fighter : fighters) {
			there += AIUnits.distance(fighter.getX(), fighter.getY(), 6100, 9000) < 200 ? 1 : 0;
		}
		assertEquals(2, there);
	}

	@Test
	void theCommandsOfTheMapComeOutNewestFirst() throws Exception {
		run("call Say(CommandsWaiting())", "loop", "exitwhen CommandsWaiting() == 0", "call Say(GetLastCommand())",
				"call Say(GetLastData())", "call PopLastCommand()", "endloop", "call PopLastCommand()",
				"call Say(GetLastCommand())", "call Say(GetLastData())");
		this.world.ai.get(0).command(1, 10);
		this.world.ai.get(0).command(2, 20);
		this.world.ai.get(0).command(1, 30);
		seconds(6);
		assertEquals(Arrays.asList(3, 1, 30, 2, 20, 1, 10, 0, 0), this.world.said);
	}

	@Test
	void aWorkerWalledInIsNotSentToBuild() throws Exception {
		run("call SetProduce(1, @far, 0)");
		final CUnit hall = hall(0);
		CUnit first = null;
		for (final CUnit unit : this.world.game.getUnitsIncludingNew()) {
			if ((first == null) && (unit.getPlayerIndex() == 0) && !unit.isBuilding()) {
				first = unit;
			}
		}
		this.world.wall(hall.getX(), hall.getY() + 1024);
		first.setPoint(hall.getX(), hall.getY() + 1024, this.world.game.getWorldCollision(),
				this.world.game.getRegionManager());
		seconds(40);
		assertEquals(1, this.world.ai.get(0).getController().getUnitCount(AIPlayersWorld.id('a', "Far").getValue(), false));
		assertTrue(AIUnits.distance(first.getX(), first.getY(), hall.getX(), hall.getY() + 1024) < 64);
		assertEquals(null, first.getCurrentOrder());
	}

	/** A Wisp in its tree and an Acolyte at its mine stand on blocked ground and leave it when they are ordered. */
	@Test
	void aWorkerOnBlockedGroundIsSentToBuild() throws Exception {
		final AIController ai = run("call Sleep(100)");
		seconds(1);
		final CUnit hall = hall(0);
		final float x = hall.getX();
		final float y = hall.getY() + 1024;
		final CUnit worker = AIConstruction.findBuilder(ai, null, x, y, -1, true);
		this.world.wall(x, y);
		worker.setPoint(x, y, this.world.game.getWorldCollision(), this.world.game.getRegionManager());
		assertNotSame(worker, AIConstruction.findBuilder(ai, null, x, y, -1, true));
		worker.setPoint(x + 128, y, this.world.game.getWorldCollision(), this.world.game.getRegionManager());
		assertSame(worker, AIConstruction.findBuilder(ai, null, x, y, -1, true));
	}

	@Test
	void theSwitchesReachTheComputerPlayer() throws Exception {
		final AIController ai = run("call SetTargetHeroes(true)", "call SetPeonsRepair(true)", "call SetGroupsFlee(true)",
				"call SetHeroesFlee(true)", "call SetUnitsFlee(true)", "call SetWatchMegaTargets(true)",
				"call SetRandomPaths(true)", "call SetSmartArtillery(true)", "call Sleep(1)", "call SetTargetHeroes(false)",
				"call SetPeonsRepair(false)", "call SetGroupsFlee(false)", "call SetHeroesFlee(false)",
				"call SetUnitsFlee(false)", "call SetWatchMegaTargets(false)");
		assertEquals("[false, false, false, false, false, false]", switches(ai));
		seconds(5);
		this.world.game.update();
		assertEquals("[true, true, true, true, true, true]", switches(ai));
		seconds(1);
		assertEquals("[false, false, false, false, false, false]", switches(ai));
	}

	private static String switches(final AIController ai) {
		return Arrays.asList(ai.targetHeroes, ai.peonsRepair, ai.groupsFlee, ai.heroesFlee, ai.unitsFlee,
				TestObjects.get(ai, "watchMegaTargets")).toString();
	}
}
