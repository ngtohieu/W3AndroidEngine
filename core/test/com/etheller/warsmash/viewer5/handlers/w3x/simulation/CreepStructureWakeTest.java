package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.LongMap;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.AllocatedBytes;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CGenericDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;

/** Which structures wake a creep that sleeps in its camp, when, and what it does then. */
class CreepStructureWakeTest extends SimulationTestWorld {
	/** Whether a creep that sleeps at the distance from the hall wakes within two beats of the hall's appearance. */
	private boolean wakes(final War3ID type, final float distance) {
		final CUnit creep = creep(type, distance);
		assertTrue(creep.isNaturallyAsleep(), "asleep when made at night");
		run(30);
		assertTrue(creep.isNaturallyAsleep(), "asleep before the hall stands");
		hall();
		boolean woke = false;
		for (int i = 0; (i < (4 * SECOND)) && !woke; i++) {
			run(1);
			woke = !creep.isNaturallyAsleep();
		}
		return woke;
	}

	@Test
	void aHallNearEnoughWakesTheCreepOnItsBeat() {
		final CUnit creep = creep(GNOLL, 1450);
		run(30);
		hall();
		run(9);
		assertTrue(creep.isNaturallyAsleep(), "asleep until 2 s after it was made");
		run(2);
		assertFalse(creep.isNaturallyAsleep());
	}

	@Test
	void theBeatGoesOnFromTheCreationOfTheCreep() {
		final CUnit creep = creep(GNOLL, 1450);
		run(50);
		hall();
		run(29);
		assertTrue(creep.isNaturallyAsleep());
		run(2);
		assertFalse(creep.isNaturallyAsleep());
	}

	@Test
	void aHall1499AwayWakesTheCreep() {
		assertTrue(wakes(GNOLL, 1499));
	}

	@Test
	void aHall1542AwayWakesNobody() {
		assertFalse(wakes(GNOLL, 1542));
	}

	@Test
	void theCollisionSizeOfTheStructureIsAddedToTheDistance() throws IOException {
		// a flying creep does not mind how long the walk is
		assertTrue(wakes(FLYER, 1570));
		makeGame();
		assertFalse(wakes(FLYER, 1574));
		makeGame();
		TestObjects.set(this.types.get(HALL), "collisionSize", 16f);
		assertFalse(wakes(FLYER, 1520));
		makeGame();
		assertTrue(wakes(FLYER, 1514));
	}

	@Test
	void treesThatMakeTheWalkTooLongKeepItAsleep() {
		treeLine(25);
		assertFalse(wakes(GNOLL, 1325));
	}

	@Test
	void treesThatAreSoonWalkedRoundDoNot() {
		treeLine(4);
		assertTrue(wakes(GNOLL, 1325));
	}

	@Test
	void aFlyingCreepDoesNotMindTheTrees() {
		treeLine(25);
		assertTrue(wakes(FLYER, 1325));
	}

	@Test
	void aHallThatIsWalledInWakesNobodyUntilTheTreesFall() {
		trees(this.grid.getCellX(HALL_X) + 20, 0, this.grid.getCellX(HALL_X) + 21, CELLS - 1);
		final CUnit creep = creep(GNOLL, 1000);
		hall();
		run(5 * SECOND);
		assertTrue(creep.isNaturallyAsleep());
		final int y = this.grid.getCellY(HALL_Y);
		for (int dy = -2; dy <= 2; dy++) {
			this.grid.setCellPathing(this.grid.getCellX(HALL_X) + 20, y + dy, (short) 0);
			this.grid.setCellPathing(this.grid.getCellX(HALL_X) + 21, y + dy, (short) 0);
		}
		run(2 * SECOND);
		assertFalse(creep.isNaturallyAsleep());
	}

	@Test
	void aLowCreepWithAShortAcquisitionRangeSleepsOn() {
		assertFalse(wakes(MURLOC, 700));
	}

	@Test
	void aCreepAboveLevelSixWakesWhateverItsRange() {
		assertTrue(wakes(GIANT, 700));
		assertTrue(wakes(STRONG, 700));
	}

	@Test
	void anAwakeCreepAboveLevelSixGoesForTheHallWhateverItsRange() {
		setDay(true);
		final CUnit giant = creep(GIANT, 1000);
		final CUnit strong = create(STRONG, CREEPS, HALL_X - 1000, HALL_Y);
		final CUnit hall = hall();
		run(3 * SECOND);
		assertEquals(hall, targetOf(giant));
		assertEquals(hall, targetOf(strong));
		assertTrue(giant.isGoingForFarStructure());
		assertTrue(strong.isGoingForFarStructure());
	}

	@Test
	void aStructureWithinTheRangeIsNoFarOne() {
		setDay(true);
		final CUnit creep = creep(GNOLL, 200);
		final CUnit hall = hall();
		run(3 * SECOND);
		assertEquals(hall, targetOf(creep));
		assertFalse(creep.isGoingForFarStructure());
	}

	@Test
	void aCreepThatCannotMoveDoesNotLookFar() {
		setDay(true);
		final CUnit rooted = creep(GNOLL, 1200);
		TestObjects.set(TestObjects.get(rooted, "movement"), "moveDisabled", true);
		hall();
		create(WISP, OWNER, HALL_X + 200, HALL_Y);
		run(3 * SECOND);
		assertNull(rooted.acquisition.structureWalks);
		assertNull(targetOf(rooted));
	}

	@Test
	void aTowerThatReachesTheCreepIsNoReasonOneThatDoesNotIs() {
		for (final float distance : new float[] { 600, 1300 }) {
			final CUnit creep = creep(GNOLL, distance);
			final CUnit tower = create(TOWER, OWNER, HALL_X, HALL_Y);
			// It would hit the creep by itself and so wake it.
			TestObjects.set(TestObjects.get(tower, "auto"), "autoAttack", false);
			run(3 * SECOND);
			assertEquals(distance == 600, creep.isNaturallyAsleep(), "at " + distance);
			this.game.removeUnit(tower);
			this.game.removeUnit(creep);
			run(1);
		}
	}

	@Test
	void aTowerUnderConstructionThatWouldReachTheCreepWakesIt() {
		final CUnit creep = creep(GNOLL, 600);
		final CUnit tower = create(TOWER, OWNER, HALL_X, HALL_Y);
		tower.setConstructing(true);
		TestObjects.set(TestObjects.get(tower, "production"), "constructingPaused", true);
		run(3 * SECOND);
		assertFalse(creep.isNaturallyAsleep());
	}

	@Test
	void aStructureOfAFriendWakesNobody() {
		this.game.getPlayer(CREEPS).setAlliance(OWNER, CAllianceType.PASSIVE, true);
		assertFalse(wakes(GNOLL, 900));
	}

	@Test
	void theDistanceIsCountedFromTheCreepsPlace() {
		final CUnit creep = creep(GNOLL, 1400);
		creep.setGuardPosition(HALL_X + 1600, HALL_Y);
		hall();
		run(3 * SECOND);
		assertTrue(creep.isNaturallyAsleep());
	}

	@Test
	void theCampComesAlongAndWalksHomeAfterwards() {
		final CUnit creep = creep(GNOLL, 1000);
		final CUnit mate = create(GNOLL, CREEPS, HALL_X + 1700, HALL_Y);
		creep.aggro.creepCamp = new CUnit.CreepCamp();
		creep.aggro.creepCamp.members.add(creep);
		creep.aggro.creepCamp.members.add(mate);
		mate.aggro.creepCamp = creep.aggro.creepCamp;
		final CUnit hall = hall();
		run((2 * SECOND) + 2);
		assertFalse(creep.isNaturallyAsleep());
		assertFalse(mate.isNaturallyAsleep(), "the camp mate that is too far for the hall itself");
		run(SECOND);
		assertTrue(creep.getX() < (HALL_X + 900), "on its way, at " + creep.getX());
		assertTrue(mate.getX() < (HALL_X + 1600), "on its way, at " + mate.getX());
		this.game.removeUnit(hall);
		run(20 * SECOND);
		assertEquals(HALL_X + 1000, creep.getX(), 60);
		assertEquals(HALL_X + 1700, mate.getX(), 60);
		assertTrue(creep.isNaturallyAsleep());
		assertTrue(mate.isNaturallyAsleep());
	}

	/** Measured on 1.29: asleep, up for the hall, home and asleep again after 14 s, up again on the next beat. */
	@Test
	void aSleepingCreepWakesAgainForAHallItHadToGiveUp() {
		final CUnit creep = creep(GNOLL, 1400);
		final CUnit hall = hall();
		run(5 * SECOND);
		assertFalse(creep.isNaturallyAsleep());
		boolean slept = false;
		for (int i = 0; (i < (20 * SECOND)) && !slept; i++) {
			run(1);
			slept = creep.isNaturallyAsleep();
		}
		assertTrue(slept, "gave up and went home");
		assertEquals(HALL_X + 1400, creep.getX(), 60);
		assertFalse(hall.isDead());
		run((2 * SECOND) + 1);
		assertFalse(creep.isNaturallyAsleep());
		run(3 * SECOND);
		assertTrue(creep.getX() < (HALL_X + 1000), "on its way again, at " + creep.getX());
	}

	@Test
	void anAwakeCreepGoesForAHallItCannotHurtAgainAndAgain() {
		setDay(true);
		final CUnit creep = creep(GNOLL, 1100);
		final CUnit mate = create(GNOLL, CREEPS, HALL_X + 1100, HALL_Y + 100);
		creep.setInvulnerable(this.game, true);
		mate.setInvulnerable(this.game, true);
		hall();
		final int walks = walksOut(creep, 45);
		assertTrue(walks >= 3, "left its place " + walks + " times");
	}

	/** How often five creeps that beat the building in the second before give it up within 40 seconds. */
	private int timesLeftOff(final boolean townHall, final float distance) {
		if (townHall) {
			this.types.get(HALL).getClassifications().add(CUnitClassification.TOWNHALL);
		}
		setDay(true);
		final CUnit[] creeps = new CUnit[5];
		for (int i = 0; i < creeps.length; i++) {
			creeps[i] = create(GNOLL, CREEPS, HALL_X + distance, HALL_Y + ((i - 2) * 60));
		}
		final CUnit hall = hall();
		int left = 0;
		int beaten = 0;
		final boolean[] beat = new boolean[creeps.length];
		for (int i = 0; i < (40 * SECOND); i++) {
			run(1);
			for (int k = 0; k < creeps.length; k++) {
				if (beat[k] && (creeps[k].aggro.guardReturn == CUnit.GUARD_RETURN_GIVE_UP)) {
					left++;
				}
				beat[k] = (creeps[k].getCurrentBehavior() == creeps[k].getAttackBehavior())
						&& creeps[k].getAttackBehavior().isWithinRange(this.game) && (targetOf(creeps[k]) == hall);
				beaten += beat[k] ? 1 : 0;
			}
		}
		assertTrue(beaten > 0, "nobody came to it");
		return left;
	}

	@Test
	void creepsBeatingATownHallStayAtIt() {
		assertEquals(0, timesLeftOff(true, 900));
	}

	@Test
	void creepsGiveUpATownHallTooFarFromTheirPlace() {
		assertTrue(timesLeftOff(true, 1400) > 0);
	}

	@Test
	void creepsGiveUpAnyOtherStructure() {
		assertTrue(timesLeftOff(false, 900) > 0);
	}

	@Test
	void aHallOneCreepGaveUpStillWakesTheOthers() {
		final CUnit creep = creep(GNOLL, 1400);
		hall();
		run(12 * SECOND);
		assertEquals(CUnit.GUARD_RETURN_GIVE_UP, creep.aggro.guardReturn);
		final CUnit other = create(GNOLL, CREEPS, HALL_X, HALL_Y + 900);
		run((2 * SECOND) + 2);
		assertFalse(other.isNaturallyAsleep());
	}

	/** Whether an awake creep has left its place for the hall within two looks. */
	private boolean leavesByDay(final War3ID type, final float distance) {
		setDay(true);
		final CUnit creep = creep(type, distance);
		run(30);
		hall();
		run(30);
		return creep.getX() < ((HALL_X + distance) - 50);
	}

	@Test
	void anAwakeCreepGoesForTheSameStructures() {
		assertTrue(leavesByDay(GNOLL, 1450));
	}

	@Test
	void anAwakeCreepMindsTheWalkToo() {
		treeLine(25);
		assertFalse(leavesByDay(GNOLL, 1325));
	}

	@Test
	void anIdleCreepIsAsleepTheMomentTheNightFalls() {
		setDay(true);
		final CUnit creep = creep(GNOLL, 1000);
		run(50);
		assertFalse(creep.isNaturallyAsleep());
		setDay(false);
		run(1);
		assertTrue(creep.isNaturallyAsleep());
		setDay(true);
		run(1);
		assertFalse(creep.isNaturallyAsleep());
	}

	@Test
	void anEnemyThatComesAsTheNightFallsIsSleptThrough() {
		setDay(true);
		final CUnit creep = creep(GNOLL, 1000);
		run(50);
		setDay(false);
		final CUnit enemy = create(MURLOC, OWNER, HALL_X + 1200, HALL_Y);
		enemy.setPaused(true, this.game);
		run(3 * SECOND);
		assertTrue(creep.isNaturallyAsleep());
		assertEquals(HALL_X + 1000, creep.getX());
	}

	@Test
	void anEnemyThatStandsThereWhenItsWakingTimeIsOverIsFought() {
		final CUnit creep = creep(GNOLL, 1000);
		run(5);
		creep.wakeUp(this.game);
		final CUnit enemy = create(MURLOC, OWNER, HALL_X + 1200, HALL_Y);
		enemy.setPaused(true, this.game);
		run(3 * SECOND);
		assertFalse(creep.isNaturallyAsleep());
		assertEquals(enemy, targetOf(creep));
	}

	private void hit(final CUnit unit, final CUnit source) {
		unit.damage(this.game, source, new CGenericDamageFlags(true, false), CAttackType.NORMAL, CDamageType.NORMAL, null, 5f);
	}

	@Test
	void aCreepWhoseAttackerIsGoneSleepsOnAtOnce() {
		final CUnit creep = creep(GNOLL, 1000);
		final CUnit attacker = create(GNOLL, OWNER, HALL_X + 1900, HALL_Y);
		run(7);
		hit(creep, attacker);
		assertFalse(creep.isNaturallyAsleep());
		this.game.removeUnit(attacker);
		run(1);
		assertTrue(creep.isNaturallyAsleep());
		assertEquals(HALL_X + 1000, creep.getX());
	}

	@Test
	void aCreepWhoseAttackerIsThereFightsIt() {
		final CUnit creep = creep(GNOLL, 1000);
		final CUnit attacker = create(GNOLL, OWNER, HALL_X + 1900, HALL_Y);
		run(7);
		hit(creep, attacker);
		run(SECOND);
		assertFalse(creep.isNaturallyAsleep());
		assertTrue(creep.getX() > (HALL_X + 1050), "at " + creep.getX());
	}

	@Test
	void aCreepAwakeForAWhileKeepsTheBeatItHad() {
		setDay(true);
		final CUnit creep = creep(GNOLL, 1450);
		run(50);
		setDay(false);
		run(1);
		assertTrue(creep.isNaturallyAsleep());
		hall();
		run(28);
		assertTrue(creep.isNaturallyAsleep());
		run(2);
		assertFalse(creep.isNaturallyAsleep());
	}

	@Test
	void aCreepAScriptLetsSleepIsAsleepAtOnceAndGetsItsBeatThen() {
		this.types.get(GNOLL).setCanSleep(false);
		final CUnit creep = creep(GNOLL, 1000);
		run(33);
		assertFalse(creep.isNaturallyAsleep());
		creep.setCanSleep(true);
		creep.updateNightSleep(this.game);
		assertTrue(creep.isNaturallyAsleep());
		hall();
		run(39);
		assertTrue(creep.isNaturallyAsleep());
		run(2);
		assertFalse(creep.isNaturallyAsleep());
	}

	/** The look for the kinds a unit prefers, at an enemy this far to its right and as far above it. */
	private boolean takesPreferred(final float aside) {
		setDay(true);
		final CUnit unit = create(GNOLL, OWNER, HALL_X, HALL_Y);
		unit.setPriorityAttackTargets(EnumSet.of(CTargetType.GROUND));
		final CUnit enemy = create(MURLOC, CREEPS, HALL_X + aside, HALL_Y + aside);
		enemy.setPaused(true, this.game);
		run(3);
		return CUnitAcquisition.acquirePriorityAttackTarget(unit, this.game, false);
	}

	@Test
	void aPreferredTargetIsTakenWithinTheAcquisitionRangeOnly() throws IOException {
		assertTrue(takesPreferred(300));
		makeGame();
		// 636 away, in the corner of the square round the unit
		assertFalse(takesPreferred(450));
	}

	@Test
	void whereInItsCellACreepStandsMakesNoDifference() throws IOException {
		for (int row = -4; row <= 4; row++) {
			// one tree near the creep's end of the straight line to a hall that is only near enough along that line
			final boolean[] answers = new boolean[2];
			for (int i = 0; i < 2; i++) {
				makeGame();
				final CUnit hall = hall();
				final CUnit creep = creep(GNOLL, 1344);
				final int x = this.grid.getCellX(HALL_X + 1184);
				final int y = this.grid.getCellY(HALL_Y + 480) + row;
				trees(x, y, x, y);
				final float inCell = i == 0 ? 1 : 31;
				creep.setPoint(HALL_X + 1344 + inCell, HALL_Y + 544 + (32 - inCell), this.game.getWorldCollision(),
						this.game.getRegionManager());
				answers[i] = this.game.getStructureLooks().isWalkShort(this.game, creep, hall);
			}
			assertEquals(answers[0], answers[1], "tree in row " + row);
		}
	}

	private List<CUnit> creepsBehindTrees(final int count) {
		final List<CUnit> creeps = new ArrayList<>();
		for (int i = 0; i < count; i++) {
			creeps.add(create(GNOLL, CREEPS, HALL_X + 1000 + ((i % 5) * 16), HALL_Y + ((i / 5) * 16)));
		}
		return creeps;
	}

	@Test
	void aLookThatFindsNoStructureMakesNothing() {
		setDay(true);
		final CUnit creep = creepsBehindTrees(1).get(0);
		run(1);
		assertTrue(CUnitAcquisition.seesStructuresFarAway(this.game, creep));
		assertEquals(0, AllocatedBytes.perRun(() -> CCreepStructures.nearest(this.game, creep)));
	}

	@Test
	void aStepSearchesItsShareOnlyAndTheOtherCreepsWaitInTheirOrder() {
		setDay(true);
		treeLine(10);
		final CUnit hall = hall();
		final List<CUnit> creeps = creepsBehindTrees(25);
		final CStructureLooks looks = this.game.getStructureLooks();
		looks.update(this.game);
		int known = 0;
		while ((known < creeps.size()) && (CCreepStructures.nearest(this.game, creeps.get(known)) == hall)) {
			known++;
		}
		assertTrue((known > 0) && (known < 15), known + " in the first step");
		for (int i = known; i < creeps.size(); i++) {
			assertNull(CCreepStructures.nearest(this.game, creeps.get(i)));
			assertTrue(creeps.get(i).acquisition.structureWalksAwaited);
		}
		int steps = 0;
		while (known < creeps.size()) {
			looks.update(this.game);
			assertTrue(++steps < 25, "every step answers someone");
			final int before = known;
			while ((known < creeps.size()) && !creeps.get(known).acquisition.structureWalksAwaited) {
				assertEquals(hall, CCreepStructures.nearest(this.game, creeps.get(known++)));
			}
			assertTrue(known > before);
			for (int i = known; i < creeps.size(); i++) {
				assertTrue(creeps.get(i).acquisition.structureWalksAwaited, "in the order they asked");
			}
		}
	}

	@Test
	void aSleepingCreepThatHadToWaitWakesBeforeItsNextBeat() {
		treeLine(10);
		final CUnit creep = creepsBehindTrees(1).get(0);
		run(12);
		hall();
		creep.acquisition.nextStructureScanTick = this.game.getGameTurnTick();
		TestObjects.set(this.game.getStructureLooks(), "workLeft", 0);
		CUnitUpdate.updateNightSleep(creep, this.game);
		assertTrue(creep.isNaturallyAsleep());
		assertTrue(creep.acquisition.structureWalksAwaited);
		run(1);
		assertFalse(creep.isNaturallyAsleep());
	}

	@Test
	void aCreepThatWaitsForItsAnswerDoesNotFallAsleepMeanwhile() {
		setDay(true);
		treeLine(10);
		final CUnit creep = creepsBehindTrees(1).get(0);
		run(12);
		hall();
		creep.acquisition.nextIdleAcquireScanTick = Integer.MAX_VALUE;
		TestObjects.set(this.game.getStructureLooks(), "workLeft", 0);
		assertNull(CCreepStructures.nearest(this.game, creep));
		setDay(false);
		CUnitUpdate.updateNightSleep(creep, this.game);
		assertFalse(creep.isNaturallyAsleep());
		creep.acquisition.nextIdleAcquireScanTick = Integer.MAX_VALUE;
		run(2);
		assertFalse(creep.isNaturallyAsleep());
		assertTrue(creep.getCurrentBehavior() != creep.getStopBehavior(), "goes for the hall");
	}

	private List<Boolean> whoWaits() {
		return whoWaits(this.game);
	}

	private static List<Boolean> whoWaits(final CSimulation game) {
		final List<Boolean> waits = new ArrayList<>();
		for (final CUnit unit : game.getUnits()) {
			waits.add(unit.acquisition.unitWaysAwaited || unit.acquisition.structureWalksAwaited);
		}
		return waits;
	}

	@Test
	void creepsThatWaitForTheirAnswerGetItInTheSameStepAfterALoad() throws IOException {
		treeLine(10);
		setDay(true);
		final List<CUnit> creeps = creepsBehindTrees(25);
		run(SECOND);
		hall();
		TestObjects.set(this.game.getStructureLooks(), "workLeft", 0);
		for (final CUnit creep : creeps) {
			assertNull(CCreepStructures.nearest(this.game, creep));
		}
		final CSimulation unsaved = this.game;
		saveAndLoad();
		assertTrue(whoWaits().contains(true));
		for (int i = 0; i < SECOND; i++) {
			run(1);
			unsaved.update();
			assertEquals(whoWaits(unsaved), whoWaits(), "step " + i);
		}
		assertFalse(whoWaits().contains(true), "each has had its turn");
	}

	@Test
	void aPausedSleeperStaysWhereItIs() {
		final CUnit creep = creep(GNOLL, 1200);
		creep.setPaused(true, this.game);
		run(2);
		hall();
		run(5 * SECOND);
		assertTrue(creep.isNaturallyAsleep());
		creep.setPaused(false, this.game);
		run((2 * SECOND) + 2);
		assertFalse(creep.isNaturallyAsleep());
	}

	@Test
	void aHiddenSleeperStaysWhereItIsAndCallsNobody() {
		final CUnit creep = creep(GNOLL, 1200);
		final CUnit other = create(MURLOC, CREEPS, HALL_X + 1200, HALL_Y + 80);
		creep.setHidden(true);
		run(2);
		hall();
		run(5 * SECOND);
		assertTrue(creep.isNaturallyAsleep());
		assertTrue(other.isNaturallyAsleep());
	}

	@Test
	void aCreepSentAcrossTheMapTakesNoFarStructure() {
		setDay(true);
		final CUnit creep = creep(GNOLL, 1200);
		run(12);
		creep.order(this.game, OrderIds.attack, new AbilityPointTarget(HALL_X + 1200, HALL_Y + 2000));
		run(1);
		hall();
		run(2 * SECOND);
		assertNull(creep.acquisition.structureWalks);
		assertTrue(creep.getY() > (HALL_Y + 200), "walks on");
	}

	@Test
	void theNearestStructureIsLookedAtFirstAndTheOthersOnlyIfItIsTooFarToWalk() {
		setDay(true);
		final CUnit creep = creep(GNOLL, 1200);
		creep.setPaused(true, this.game);
		final CUnit hall = hall();
		create(HALL, OWNER, HALL_X, HALL_Y - 700);
		run(1);
		assertEquals(hall, CCreepStructures.nearest(this.game, creep));
		assertEquals(1, ((Map<?, ?>) TestObjects.get(creep.acquisition.structureWalks, "byStructurePlace")).size());
	}

	/** What the creep attacks or walks to in order to attack it. */
	/** What a Gnoll goes for that has been at its place for a moment, by day. */
	private CUnit takes(final CUnit gnoll) {
		run((3 * SECOND) / 2);
		return targetOf(gnoll);
	}

	@Test
	void aHallAndAnUnarmedUnitFarAwayAreLeftForWhatIsInItsOwnRange() {
		setDay(true);
		final CUnit gnoll = creep(GNOLL, 1200);
		final CUnit soldier = create(GNOLL, OWNER, HALL_X + 800, HALL_Y);
		TestObjects.set(TestObjects.get(soldier, "auto"), "autoAttack", false);
		create(WISP, OWNER, HALL_X + 300, HALL_Y);
		hall();
		assertEquals(soldier, takes(gnoll));
	}

	@Test
	void aSleepingCreepDoesNotWakeForAnUnarmedUnit() {
		final CUnit gnoll = creep(GNOLL, 1200);
		run(2);
		create(WISP, OWNER, HALL_X, HALL_Y);
		run(5 * SECOND);
		assertTrue(gnoll.isNaturallyAsleep());
	}

	/** How often the creep leaves its place in this many seconds. */
	private int walksOut(final CUnit creep, final int seconds) {
		int walks = 0;
		boolean away = false;
		for (int i = 0; i < (seconds * SECOND); i++) {
			run(1);
			final double distance = CUnitAggro.distanceFromGuardSpot(creep);
			if (!away && (distance > 100)) {
				away = true;
				walks++;
			}
			away &= distance > 32;
		}
		return walks;
	}
}
