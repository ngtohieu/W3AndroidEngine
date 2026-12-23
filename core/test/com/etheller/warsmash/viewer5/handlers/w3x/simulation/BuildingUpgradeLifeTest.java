package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.CAbilityBuildInProgress;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.queue.CAbilityQueue;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.queue.CAbilityRally;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.upgrade.CAbilityUpgrade;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;

/** A building that becomes the next one of its line, whatever comes in between: what is paid, counted, fed and usable. */
class BuildingUpgradeLifeTest extends SimulationTestWorld {
	private static final War3ID KEEP = War3ID.fromString("hkee");
	private static final War3ID CASTLE = War3ID.fromString("hcas");
	private static final War3ID GUARD = War3ID.fromString("hgtx");
	private static final int GOLD = 1000;
	private static final int COST = 200;
	private static final int BUILD_TIME = 10;
	private static final int FOOD_CAP = 20;

	private enum End {
		FINISHED, CANCELLED, CANCELLED_TWICE, KILLED, REMOVED, GIVEN, GIVEN_THEN_CANCELLED, GIVEN_THEN_KILLED, TYPE_CHANGED,
		TYPE_CHANGED_THEN_CANCELLED, TYPE_CHANGED_THEN_KILLED
	}

	private CUnit building;

	@BeforeEach
	void line() {
		upgradable(HALL, KEEP, 12);
		upgradable(KEEP, CASTLE, 14);
		upgradable(CASTLE, null, 16);
		upgradable(GUARD, null, 3);
	}

	private void upgradable(final War3ID id, final War3ID next, final int foodMade) {
		final CUnitType type = type(id, true, 0, 0, id.equals(GUARD) ? 700 : 0);
		TestObjects.set(type, "goldCost", COST);
		TestObjects.set(type, "lumberCost", COST / 2);
		TestObjects.set(type, "buildTime", BUILD_TIME);
		TestObjects.set(type, "foodMade", foodMade);
		TestObjects.set(type, "maxLife", 1000);
		TestObjects.set(type, "defenseType", id.equals(GUARD) ? CDefenseType.LARGE : CDefenseType.FORT);
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(type, "upgradesTo", next == null ? new ArrayList<>() : new ArrayList<>(List.of(next)));
		TestObjects.set(type, "unitsTrained", id.equals(GUARD) ? new ArrayList<>() : new ArrayList<>(List.of(WISP)));
	}

	@Override
	void addAbilities(final CSimulation simulation, final CUnit unit, final War3ID typeId) {
		final CUnitType type = this.types.get(typeId);
		if (!type.getUnitsTrained().isEmpty()) {
			unit.add(simulation, new CAbilityQueue(simulation.getHandleIdAllocator().createHandleId(), type.getUnitsTrained(),
					List.of()));
			unit.add(simulation, new CAbilityRally(simulation.getHandleIdAllocator().createHandleId()));
		}
		if (!type.getUpgradesTo().isEmpty()) {
			unit.add(simulation, new CAbilityUpgrade(simulation.getHandleIdAllocator().createHandleId(), type.getUpgradesTo()));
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
			player(index).setFoodCap(FOOD_CAP);
		}
		TestObjects.set(this.game.getGameplayConstants(), "foodCeiling", 100);
		TestObjects.set(this.game.getGameplayConstants(), "upgradeRefundRate", 0.75f);
		this.building = hall();
		player(OWNER).setUnitFoodMade(this.building, 12);
		player(OWNER).addTechtreeUnlocked(this.game, HALL);
	}

	private void again() throws IOException {
		final int id = this.building.getHandleId();
		saveAndLoad();
		this.building = this.game.getUnit(id);
	}

	/** Every living building is counted for its owner as what it is or is becoming, and makes the food of its type. */
	private void assertBooks(final String when) {
		for (final int index : new int[] { OWNER, OWNER + 1 }) {
			final boolean here = !this.building.isDead() && !this.building.isRemovedFromGame()
					&& (this.building.getPlayerIndex() == index);
			int inProgress = 0;
			for (final War3ID id : new War3ID[] { HALL, KEEP, CASTLE, GUARD }) {
				inProgress += player(index).getTechtreeInProgress(id);
				if (!here) {
					assertEquals(0, player(index).getTechtreeUnlocked(id), when + " " + id + " of " + index);
				}
			}
			if (here) {
				assertEquals(1, player(index).getTechtreeUnlocked(this.building.getTypeId()), when);
			}
			assertEquals(here && this.building.isUpgrading() ? 1 : 0, inProgress, when + " in progress of " + index);
			assertEquals(FOOD_CAP + (here ? this.building.getUnitType().getFoodMade() : 0), player(index).getFoodCap(),
					when + " food made of " + index);
		}
	}

	private void end(final End end) {
		if (end.name().startsWith("GIVEN")) {
			this.building.changeOwner(this.game, OWNER + 1, true);
		}
		else if (end.name().startsWith("TYPE_CHANGED")) {
			this.building.setTypeId(this.game, GUARD, true);
			player(this.building.getPlayerIndex()).setUnitFoodMade(this.building, 3);
			assertTrue(this.building.isUpgrading(), end + "");
			assertBooks(end + "");
		}
		if (end.name().contains("CANCELLED")) {
			this.building.order(this.game, OrderIds.cancel, null);
		}
		if (end == End.CANCELLED_TWICE) {
			this.building.order(this.game, OrderIds.cancel, null);
		}
		if (end.name().contains("KILLED")) {
			this.building.kill(this.game);
		}
		if (end == End.REMOVED) {
			this.game.removeUnit(this.building);
		}
	}

	@ParameterizedTest
	@EnumSource(End.class)
	void isCountedFedAndPaidOnce(final End end) throws IOException {
		for (final boolean loaded : new boolean[] { false, true }) {
			for (final int steps : new int[] { 1, 100, 198 }) {
				final String when = end + " after " + steps + (loaded ? " loaded" : "");
				newGame();
				assertBooks(when);
				assertTrue(this.building.order(this.game, KEEP.getValue(), null), when);
				assertEquals(GOLD - COST, player(OWNER).getGold(), when);
				run(steps);
				assertBooks(when);
				if (loaded) {
					again();
				}
				end(end);
				run(1);
				assertBooks(when);
				final boolean cancelled = end.name().contains("CANCELLED");
				final int payer = end.name().startsWith("GIVEN") ? OWNER + 1 : OWNER;
				if (cancelled) {
					assertEquals((payer == OWNER ? GOLD - COST : GOLD) + ((COST * 3) / 4), player(payer).getGold(), when);
				}
				run(BUILD_TIME * SECOND);
				assertBooks(when);
				if (this.building.isDead() || this.building.isRemovedFromGame()) {
					continue;
				}
				final War3ID typed = cancelled ? end.name().startsWith("TYPE") ? GUARD : HALL : KEEP;
				assertEquals(typed, this.building.getTypeId(), when);
				assertFalse(this.building.isConstructingOrUpgrading(), when);
				assertTrue(this.building.getFirstAbilityOfType(CAbilityBuildInProgress.class) == null, when);
				if (!typed.equals(GUARD)) {
					assertTrue(this.building.order(this.game, WISP.getValue(), null), when + " does not train");
					this.building.order(this.game, OrderIds.cancel, null);
					assertTrue(this.building.order(this.game, (typed.equals(HALL) ? KEEP : CASTLE).getValue(), null),
							when + " does not go on");
					run((BUILD_TIME + 1) * SECOND);
					assertEquals(typed.equals(HALL) ? KEEP : CASTLE, this.building.getTypeId(), when);
					assertBooks(when);
				}
				this.building.kill(this.game);
				run(1);
				assertBooks(when + " and dead");
			}
		}
	}

	/** One of another type that is still becoming a third does nothing the other type can before it is done. */
	@Test
	void doesNothingOfItsNewTypeBeforeItIsDone() throws IOException {
		newGame();
		this.building.order(this.game, KEEP.getValue(), null);
		run(SECOND);
		this.building.setTypeId(this.game, CASTLE, true);
		assertFalse(this.building.order(this.game, WISP.getValue(), null));
		run(1);
		assertFalse(this.building.isBuildQueueActive());
	}

	@Test
	void keepsItsRallyPointAndHasTheArmsAndArmourOfItsNewType() throws IOException {
		TestObjects.set(this.types.get(HALL), "upgradesTo", new ArrayList<>(List.of(GUARD)));
		newGame();
		final AbilityPointTarget rally = new AbilityPointTarget(1000, 1000);
		assertTrue(this.building.order(this.game, OrderIds.setrally, rally));
		assertEquals(0, this.building.getCurrentAttacks().size());
		this.building.order(this.game, GUARD.getValue(), null);
		run((BUILD_TIME + 1) * SECOND);
		assertEquals(GUARD, this.building.getTypeId());
		assertEquals(rally, this.building.getRallyPoint());
		assertEquals(1, this.building.getCurrentAttacks().size());
		assertEquals(CDefenseType.LARGE, this.building.getDefenseType());
		final CUnit gnoll = create(GNOLL, CREEPS, HALL_X + 400, HALL_Y);
		final float life = gnoll.getLife();
		run(5 * SECOND);
		assertTrue(gnoll.isDead() || (gnoll.getLife() < life));
	}

	/** While something is in training no upgrade starts, and while an upgrade runs nothing is trained. */
	@Test
	void trainsOrBecomesTheNext() throws IOException {
		newGame();
		assertTrue(this.building.order(this.game, WISP.getValue(), null));
		assertFalse(this.building.order(this.game, KEEP.getValue(), null));
		assertEquals(GOLD, player(OWNER).getGold());
		this.building.order(this.game, OrderIds.cancel, null);
		assertTrue(this.building.order(this.game, KEEP.getValue(), null));
		run(1);
		this.building.order(this.game, WISP.getValue(), null);
		assertFalse(this.building.isBuildQueueActive());
		run(BUILD_TIME * SECOND);
		assertNotNull(this.building.getFirstAbilityOfType(CAbilityQueue.class));
		assertFalse(this.building.isBuildQueueActive());
	}

	/** A script's negative progress is a finished one, as any of 100 and more. */
	@Test
	void isDoneAtOnceWhenAScriptGivesANegativeProgress() throws Exception {
		for (final int percent : new int[] { -1, Integer.MIN_VALUE, 100, 200 }) {
			newGame();
			this.building.order(this.game, KEEP.getValue(), null);
			run(SECOND);
			assertTrue(this.building.isUpgrading());
			setUpgradeProgress(percent);
			run(2);
			assertFalse(this.building.isUpgrading(), "set to " + percent);
			assertEquals(KEEP, this.building.getTypeId());
		}
		newGame();
		this.building.order(this.game, KEEP.getValue(), null);
		run(SECOND);
		setUpgradeProgress(0);
		run(2);
		assertTrue(this.building.isUpgrading());
	}

	private void setUpgradeProgress(final int percent) throws Exception {
		final JassProgram program = new JassProgram();
		for (final String type : new String[] { "unit", "player", "race", "event", "location", "destructable",
				"leaderboard" }) {
			program.getGlobalScope().registerHandleType(type);
		}
		final Object natives = TestObjects.allocate(Class.forName("com.etheller.warsmash.parsers.jass.CampaignNatives"));
		TestObjects.set(natives, "program", program);
		TestObjects.set(natives, "globals", program.getGlobalScope());
		TestObjects.set(natives, "simulation", this.game);
		TestObjects.call(natives, "registerUnits", new Class<?>[0]);
		program.getJassNativeManager().getUndeclaredNative("UnitSetUpgradeProgress").call(
				List.of(new HandleJassValue(program.getGlobalScope().getHandleType("unit"), this.building),
						IntegerJassValue.of(percent)),
				program.getGlobalScope(), null);
	}
}
