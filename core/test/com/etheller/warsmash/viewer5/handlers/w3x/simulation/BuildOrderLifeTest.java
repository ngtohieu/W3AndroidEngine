package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.AbstractCAbilityBuild;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.CAbilityHumanBuild;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.CAbilityHumanRepair;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.CAbilityNightElfBuild;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.CAbilityOrcBuild;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.CAbilityUndeadBuild;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityCargoHold;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityLoad;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.build.CBehaviorOrcBuild;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetPoint;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CBuildingPathingType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;

/**
 * A worker with an order to build and one at work, whatever happens to it: what was paid is either in a building or paid
 * back to who paid it, once.
 */
class BuildOrderLifeTest extends SimulationTestWorld {
	private static final War3ID TOWER = War3ID.fromString("owtw");
	private static final War3ID TREE = War3ID.fromString("etrp");
	private static final War3ID REPAIR = War3ID.fromString("Ahrp");
	private static final War3ID SHEEP = War3ID.fromString("nshe");
	private static final int GOLD = 1000;
	private static final int COST = 200;
	private static final int FOOD = 3;
	private static final float SITE_X = 2560;
	private static final float SITE_Y = 2560;

	private enum Race {
		ORC(TOWER, "opeo"), NIGHT_ELF(TREE, "ewsq"), HUMAN(TOWER, "hpea"), UNDEAD(TOWER, "uaco");

		private final War3ID building;
		private final War3ID worker;

		Race(final War3ID building, final String worker) {
			this.building = building;
			this.worker = War3ID.fromString(worker);
		}
	}

	private enum Event {
		NOTHING, STOPPED, KILLED, STUNNED, STUNNED_THEN_KILLED, STUNNED_THEN_STOPPED, GIVEN, POLYMORPHED, TYPE_CHANGED, DEPRIVED, LOADED,
		PLACE_TAKEN, ORDERED_ELSEWHERE, ORDERED_AGAIN, REMOVED, REMOVED_TWICE, REMOVED_AFTER_DEATH, STUNNED_THEN_REMOVED,
		GIVEN_THEN_REMOVED, GIVEN_AND_BACK, GIVEN_THEN_KILLED, STUNNED_THEN_GIVEN, LOADED_THEN_REMOVED, HIDDEN_THEN_REMOVED,
		SITES_WAIT_THEN_REMOVED, SITES_WAIT_THEN_GIVEN, STOPPED_THEN_REMOVED
	}

	private static final EnumSet<Event> PAID_BACK_AT_ONCE = EnumSet.of(Event.STOPPED, Event.KILLED, Event.STUNNED_THEN_KILLED,
			Event.GIVEN, Event.REMOVED, Event.REMOVED_TWICE, Event.REMOVED_AFTER_DEATH, Event.STUNNED_THEN_REMOVED,
			Event.GIVEN_THEN_REMOVED, Event.GIVEN_AND_BACK, Event.GIVEN_THEN_KILLED, Event.STUNNED_THEN_GIVEN,
			Event.HIDDEN_THEN_REMOVED, Event.SITES_WAIT_THEN_REMOVED, Event.SITES_WAIT_THEN_GIVEN, Event.STOPPED_THEN_REMOVED);

	private CUnit worker;

	@BeforeEach
	void moreTypes() {
		for (final War3ID id : new War3ID[] { TOWER, TREE }) {
			final CUnitType building = type(id, true, 0, 0, 0);
			TestObjects.set(building, "goldCost", COST);
			TestObjects.set(building, "lumberCost", COST / 2);
			TestObjects.set(building, "foodUsed", FOOD);
			TestObjects.set(building, "goldRepairCost", COST);
			TestObjects.set(building, "lumberRepairCost", COST / 2);
			TestObjects.set(building, "repairTime", 60);
			TestObjects.set(building, "buildTime", 20);
			TestObjects.set(building, "preventedPathingTypes", EnumSet.noneOf(CBuildingPathingType.class));
			TestObjects.set(building, "requiredPathingTypes", EnumSet.noneOf(CBuildingPathingType.class));
		}
		TestObjects.set(this.types.get(TREE), "classifications", EnumSet.of(CUnitClassification.ANCIENT));
		for (final Race race : Race.values()) {
			TestObjects.set(type(race.worker, false, 1, 0, 0), "cargoSize", 1);
		}
		type(SHEEP, false, 1, 0, 0);
	}

	@Override
	void addAbilities(final CSimulation simulation, final CUnit unit, final War3ID typeId) {
		final int id = simulation.getHandleIdAllocator().createHandleId();
		if (typeId.equals(Race.ORC.worker)) {
			unit.add(simulation, new CAbilityOrcBuild(id, List.of(TOWER)));
		}
		else if (typeId.equals(Race.NIGHT_ELF.worker)) {
			unit.add(simulation, new CAbilityNightElfBuild(id, List.of(TREE)));
		}
		else if (typeId.equals(Race.UNDEAD.worker)) {
			unit.add(simulation, new CAbilityUndeadBuild(id, List.of(TOWER)));
		}
		else if (typeId.equals(Race.HUMAN.worker)) {
			unit.add(simulation, new CAbilityHumanBuild(id, List.of(TOWER)));
			unit.add(simulation, new CAbilityHumanRepair(simulation.getHandleIdAllocator().createHandleId(), REPAIR, REPAIR,
					EnumSet.of(CTargetType.STRUCTURE), 0f, 0.15f, 0.6f, 0.35f, 1.5f, 50f));
		}
		else if (typeId.equals(ZEPPELIN)) {
			unit.add(simulation, new CAbilityCargoHold(id, REPAIR, REPAIR, 8, 0, 100, EnumSet.of(CTargetType.GROUND)));
		}
	}

	private CPlayer player(final int index) {
		return this.game.getPlayer(index);
	}

	private void newGame() throws IOException {
		makeGame();
		for (final int index : new int[] { OWNER, OWNER + 1 }) {
			player(index).setGold(GOLD);
			player(index).setLumber(GOLD);
			player(index).setFoodCap(100);
		}
		TestObjects.set(this.game.getGameplayConstants(), "foodCeiling", 100);
		TestObjects.set(this.game.getGameplayConstants(), "constructionRefundRate", 1f);
	}

	private void orderBuilding(final Race race, final float x) {
		assertTrue(this.worker.order(this.game, race.building.getValue(), new AbilityPointTarget(x, SITE_Y)));
	}

	private void saveAndLoadWorker() throws IOException {
		final int id = this.worker.getHandleId();
		saveAndLoad();
		this.worker = this.game.getUnit(id);
	}

	private void stun() {
		this.worker.addStateModBuff(new StateModBuff(StateModBuffType.STUN, 1));
		this.worker.computeUnitState(this.game, StateModBuffType.STUN);
	}

	private void wake() {
		((List<?>) TestObjects.get(this.worker, "stateModBuffs")).clear();
		this.worker.computeUnitState(this.game, StateModBuffType.STUN);
	}

	private void happen(final Race race, final Event event) {
		switch (event) {
		case STOPPED:
			this.worker.order(this.game, OrderIds.stop, null);
			break;
		case KILLED:
			this.worker.kill(this.game);
			break;
		case STUNNED:
			stun();
			run(2 * SECOND);
			wake();
			break;
		case STUNNED_THEN_KILLED:
			stun();
			run(2);
			this.worker.kill(this.game);
			break;
		case STUNNED_THEN_STOPPED:
			stun();
			run(2);
			this.worker.order(this.game, OrderIds.stop, null);
			run(2);
			wake();
			break;
		case GIVEN:
			this.worker.changeOwner(this.game, OWNER + 1, true);
			break;
		case POLYMORPHED:
			this.worker.addStateModBuff(new StateModBuff(StateModBuffType.POLYMORPHED, 1));
			this.worker.computeUnitState(this.game, StateModBuffType.POLYMORPHED);
			run(2 * SECOND);
			((List<?>) TestObjects.get(this.worker, "stateModBuffs")).clear();
			this.worker.computeUnitState(this.game, StateModBuffType.POLYMORPHED);
			break;
		case TYPE_CHANGED:
			this.worker.setTypeId(this.game, SHEEP, true);
			break;
		case DEPRIVED:
			this.worker.remove(this.game, this.worker.getFirstAbilityOfType(AbstractCAbilityBuild.class));
			break;
		case LOADED:
			CAbilityLoad.loadUnit(this.game, create(ZEPPELIN, OWNER, this.worker.getX(), this.worker.getY()), this.worker,
					false);
			break;
		case PLACE_TAKEN:
			create(HALL, OWNER, SITE_X, SITE_Y);
			break;
		case ORDERED_ELSEWHERE:
			this.worker.order(this.game, OrderIds.move, new AbilityPointTarget(1000, 1000));
			break;
		case ORDERED_AGAIN:
			orderBuilding(race, SITE_X + 640);
			break;
		case REMOVED:
			this.game.removeUnit(this.worker);
			break;
		case REMOVED_TWICE:
			this.game.removeUnit(this.worker);
			this.game.removeUnit(this.worker);
			break;
		case REMOVED_AFTER_DEATH:
			this.worker.kill(this.game);
			this.game.removeUnit(this.worker);
			break;
		case STUNNED_THEN_REMOVED:
			stun();
			run(2);
			this.game.removeUnit(this.worker);
			break;
		case GIVEN_THEN_REMOVED:
			this.worker.changeOwner(this.game, OWNER + 1, true);
			this.game.removeUnit(this.worker);
			break;
		case GIVEN_AND_BACK:
			this.worker.changeOwner(this.game, OWNER + 1, true);
			this.worker.changeOwner(this.game, OWNER, true);
			break;
		case GIVEN_THEN_KILLED:
			this.worker.changeOwner(this.game, OWNER + 1, true);
			this.worker.kill(this.game);
			break;
		case STUNNED_THEN_GIVEN:
			stun();
			run(2);
			this.worker.changeOwner(this.game, OWNER + 1, true);
			run(2);
			wake();
			break;
		case LOADED_THEN_REMOVED:
			CAbilityLoad.loadUnit(this.game, create(ZEPPELIN, OWNER, this.worker.getX(), this.worker.getY()), this.worker,
					false);
			run(2);
			this.game.removeUnit(this.worker);
			break;
		case HIDDEN_THEN_REMOVED:
			this.worker.setHidden(true);
			run(2);
			this.game.removeUnit(this.worker);
			break;
		case SITES_WAIT_THEN_REMOVED:
		case SITES_WAIT_THEN_GIVEN:
			for (int i = 1; i < 3; i++) {
				this.worker.order(this.game, new COrderTargetPoint(OWNER,
						this.worker.getFirstAbilityOfType(AbstractCAbilityBuild.class).getHandleId(),
						race.building.getValue(), new AbilityPointTarget(SITE_X + (i * 512), SITE_Y), false), true);
			}
			if (event == Event.SITES_WAIT_THEN_GIVEN) {
				this.worker.changeOwner(this.game, OWNER + 1, true);
			}
			else {
				this.game.removeUnit(this.worker);
			}
			break;
		case STOPPED_THEN_REMOVED:
			this.worker.order(this.game, OrderIds.stop, null);
			this.game.removeUnit(this.worker);
			break;
		default:
			break;
		}
	}

	private int buildings(final Race race) {
		int count = 0;
		for (final CUnit unit : this.game.getUnits()) {
			if (unit.getTypeId().equals(race.building) && !unit.isDead()) {
				count++;
			}
		}
		return count;
	}

	/** Both players' books: every building that stands was paid for, and nothing else was. */
	private void assertBooks(final Race race, final String when) {
		final int standing = buildings(race);
		assertEquals((2 * GOLD) - (standing * COST), player(OWNER).getGold() + player(OWNER + 1).getGold(), when + " gold");
		assertEquals((2 * GOLD) - ((standing * COST) / 2), player(OWNER).getLumber() + player(OWNER + 1).getLumber(),
				when + " lumber");
		int constructing = 0;
		for (final int index : new int[] { OWNER, OWNER + 1 }) {
			int food = 0;
			for (final CUnit unit : this.game.getUnits()) {
				if (unit.getTypeId().equals(race.building) && !unit.isDead() && (unit.getPlayerIndex() == index)) {
					food += FOOD;
					constructing += unit.isConstructing() ? 1 : 0;
				}
			}
			assertEquals(food, player(index).getFoodUsed(), when + " food of " + index);
		}
		assertEquals(constructing, player(OWNER).getTechtreeInProgress(race.building)
				+ player(OWNER + 1).getTechtreeInProgress(race.building), when + " in progress");
	}

	@ParameterizedTest
	@EnumSource(Event.class)
	void whatWasPaidOnTheWayStandsOrComesBack(final Event event) throws IOException {
		for (final Race race : Race.values()) {
			for (final int moment : new int[] { 1, SECOND, stepsToTheSite(race) - 1 }) {
				String unsaved = null;
				for (int saved = 0; saved < 3; saved++) {
					final String when = race + " " + event + " at " + moment + " saved " + saved;
					final String end = play(race, event, moment, saved, when);
					if (unsaved == null) {
						unsaved = end;
					}
					assertEquals(unsaved, end, when);
				}
			}
		}
	}

	/** How many steps the worker walks before the building stands there. */
	private int stepsToTheSite(final Race race) throws IOException {
		newGame();
		this.worker = create(race.worker, OWNER, SITE_X - 700, SITE_Y);
		orderBuilding(race, SITE_X);
		int steps = 0;
		while (buildings(race) == 0) {
			run(1);
			steps++;
		}
		return steps;
	}

	private String play(final Race race, final Event event, final int moment, final int saved, final String when)
			throws IOException {
		newGame();
		this.worker = create(race.worker, OWNER, SITE_X - 700, SITE_Y);
		orderBuilding(race, SITE_X);
		run(moment);
		assertEquals(GOLD - COST, player(OWNER).getGold(), when);
		assertEquals(FOOD, player(OWNER).getFoodUsed(), when);
		if (saved == 1) {
			saveAndLoadWorker();
		}
		final CUnit before = this.worker;
		happen(race, event);
		if ((buildings(race) == 0) && PAID_BACK_AT_ONCE.contains(event)) {
			assertEquals(GOLD, player(OWNER).getGold(), when + " at once");
			assertEquals(GOLD, player(OWNER).getLumber(), when + " at once");
		}
		if (saved == 2) {
			saveAndLoadWorker();
		}
		final CUnit unit = this.worker == null ? before : this.worker;
		run(6 * SECOND);
		if (event == Event.LOADED) {
			final CUnit zeppelin = this.worker.getLoadedIn();
			assertTrue(this.worker.isHidden(), when);
			zeppelin.kill(this.game);
		}
		run(50 * SECOND);
		assertBooks(race, when);
		assertEquals(GOLD, player(OWNER + 1).getGold(), when + " paid by the first player");
		final boolean builds = (event == Event.NOTHING) || (event == Event.STUNNED) || (event == Event.ORDERED_AGAIN);
		if (builds) {
			assertEquals(1, buildings(race), when);
		}
		if ((this.worker != null) && !unit.isDead() && !unit.isRemovedFromGame()) {
			assertFalse(this.worker.isHidden() || this.worker.isPaused() || this.worker.isInvulnerable(),
					when + " " + describe(this.worker));
			assertTrue(this.worker.order(this.game, OrderIds.move, new AbilityPointTarget(1000, 3000)), when);
			run(SECOND);
			assertTrue(this.worker.getCurrentBehavior() == this.worker.getMoveBehavior(), when + " deaf");
		}
		return player(OWNER).getGold() + "/" + player(OWNER).getLumber() + " " + player(OWNER + 1).getGold() + "/"
				+ player(OWNER + 1).getLumber() + " food " + player(OWNER).getFoodUsed() + "/"
				+ player(OWNER + 1).getFoodUsed();
	}

	/** Three sites in a row and gold for two: the third order is refused when its turn comes and costs nothing. */
	@Test
	void queuedOrdersArePaidWhenTheirTurnComes() throws IOException {
		for (final Race race : new Race[] { Race.ORC, Race.HUMAN, Race.UNDEAD }) {
			newGame();
			player(OWNER).setGold((2 * COST) + 50);
			this.worker = create(race.worker, OWNER, SITE_X - 400, SITE_Y);
			for (int i = 0; i < 3; i++) {
				this.worker.order(this.game, new COrderTargetPoint(OWNER,
						this.worker.getFirstAbilityOfType(AbstractCAbilityBuild.class).getHandleId(),
						race.building.getValue(), new AbilityPointTarget(SITE_X + (i * 512), SITE_Y), false), i > 0);
			}
			assertEquals(COST + 50, player(OWNER).getGold(), race + "");
			run(120 * SECOND);
			assertEquals(2, buildings(race), race + "");
			assertEquals(50, player(OWNER).getGold(), race + "");
			assertEquals(2 * FOOD, player(OWNER).getFoodUsed(), race + "");
			assertTrue(this.worker.isIdleForAttack(), race + "");
		}
	}

	/** A late worker kept a little way from the taken site, by those that stand there, gives the order up where it is. */
	@Test
	void aWorkerHeldUpNearATakenSiteGivesTheOrderUp() throws IOException {
		final int[] pixels = new int[16];
		Arrays.fill(pixels, 0xFFFF00FF);
		TestObjects.set(this.types.get(TOWER), "buildingPathingPixelMap", new ArgbImage(4, 4, pixels));
		TestObjects.set(this.types.get(TOWER), "preventedPathingTypes", EnumSet.of(CBuildingPathingType.UNBUILDABLE));
		newGame();
		this.worker = create(Race.ORC.worker, OWNER, SITE_X, SITE_Y + 1000);
		orderBuilding(Race.ORC, SITE_X);
		run(1);
		final CBehaviorOrcBuild build = (CBehaviorOrcBuild) ((CBehaviorMove) this.worker.getCurrentBehavior())
				.getRangedBehavior();
		this.worker.setPoint(SITE_X, SITE_Y + 160, this.game.getWorldCollision(), this.game.getRegionManager());
		assertFalse(build.actsWhereHeldUp(this.game), "nothing stands there yet");
		create(TOWER, OWNER, SITE_X, SITE_Y);
		this.worker.setPoint(SITE_X, SITE_Y + 600, this.game.getWorldCollision(), this.game.getRegionManager());
		assertFalse(build.actsWhereHeldUp(this.game), "still a long way off");
		this.worker.setPoint(SITE_X, SITE_Y + 160, this.game.getWorldCollision(), this.game.getRegionManager());
		assertTrue(build.actsWhereHeldUp(this.game));
		assertTrue(build.isWithinRange(this.game));
	}

	/** The workers of a group are all charged at the order; one that comes late learns at the site that it is taken. */
	@Test
	void aWorkerWalksUpToASiteThatWasTakenAndIsPaidBackThere() throws IOException {
		for (final War3ID id : new War3ID[] { TOWER, TREE }) {
			TestObjects.set(this.types.get(id), "preventedPathingTypes", EnumSet.of(CBuildingPathingType.UNBUILDABLE));
		}
		for (final Race race : Race.values()) {
			for (int saved = 0; saved < 2; saved++) {
				final String when = race + " saved " + saved;
				newGame();
				final int first = create(race.worker, OWNER, SITE_X - 300, SITE_Y).getHandleId();
				this.worker = create(race.worker, OWNER, SITE_X + 1000, SITE_Y);
				final CUnit third = create(race.worker, OWNER, SITE_X, SITE_Y - 1000);
				final int thirdId = third.getHandleId();
				orderBuilding(race, SITE_X);
				for (final CUnit unit : new CUnit[] { this.game.getUnit(first), third }) {
					assertTrue(unit.order(this.game, race.building.getValue(), new AbilityPointTarget(SITE_X, SITE_Y)));
				}
				assertEquals(GOLD - (3 * COST), player(OWNER).getGold(), when);
				while (buildings(race) == 0) {
					run(1);
				}
				run(5);
				if (saved == 1) {
					saveAndLoadWorker();
				}
				assertEquals(GOLD - (3 * COST), player(OWNER).getGold(), when + " paid back on the way");
				run(20 * SECOND);
				assertEquals(1, buildings(race), when);
				assertEquals(GOLD - COST, player(OWNER).getGold(), when);
				assertEquals(FOOD, player(OWNER).getFoodUsed(), when);
				for (final int id : new int[] { this.worker.getHandleId(), thirdId }) {
					final CUnit late = this.game.getUnit(id);
					assertTrue(late.isIdleForAttack(), when);
					final double left = Math.hypot(late.getX() - SITE_X, late.getY() - SITE_Y);
					assertTrue(left < 300, when + " stopped " + left + " from the site");
				}
			}
		}
	}
}
